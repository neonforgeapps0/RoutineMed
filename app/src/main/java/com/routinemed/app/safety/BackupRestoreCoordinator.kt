package com.routinemed.app.safety

import com.routinemed.app.data.models.LogEntry
import com.routinemed.app.data.models.LogStatus
import com.routinemed.app.data.models.Medication
import com.routinemed.app.data.models.RoutineType
import com.routinemed.app.data.remote.AuthService
import com.routinemed.app.data.remote.FirestoreService
import com.routinemed.app.data.remote.models.AuditActionType
import com.routinemed.app.data.remote.models.LogDocument
import com.routinemed.app.data.remote.models.MedicationDocument
import com.routinemed.app.data.repository.LogRepository
import com.routinemed.app.data.repository.MedicationRepository
import com.routinemed.app.reminders.ReminderStateManager
import javax.inject.Inject
import javax.inject.Singleton

sealed class RestoreResult {
    data class Success(
        val medicationsImported: Int,
        val logsImported: Int
    ) : RestoreResult()

    data class PartialSuccess(
        val medicationsImported: Int,
        val logsImported: Int,
        val warnings: List<String>
    ) : RestoreResult()

    data class Failure(val reason: String) : RestoreResult()
}

@Singleton
class BackupRestoreCoordinator @Inject constructor(
    private val authService: AuthService,
    private val firestoreService: FirestoreService,
    private val medicationRepository: MedicationRepository,
    private val logRepository: LogRepository,
    private val reminderStateManager: ReminderStateManager,
    private val appDiagnosticsLogger: AppDiagnosticsLogger,
    private val auditedMutationExecutor: AuditedMutationExecutor,
    private val reminderRestoreCoordinator: ReminderRestoreCoordinator,
    private val restoreStateStore: RestoreStateStore
) {
    companion object {
        private const val TAG = "BackupRestore"
    }

    suspend fun restoreForCurrentUser(): RestoreResult {
        val userId = authService.userId ?: return RestoreResult.Failure("No signed-in user")

        return try {
            val remoteMedications = firestoreService.getMedications(userId)
            val remoteLogs = firestoreService.getRecentLogs(userId, 200)
            val localMedications = medicationRepository.getAllActiveMedicationsOnce()
            val localLogs = logRepository.getRecentLogsOnce(500)

            val medicationIdsByFingerprint = localMedications.associateBy(
                keySelector = { it.restoreFingerprint() },
                valueTransform = { it.id }
            ).toMutableMap()

            var importedMedications = 0
            remoteMedications.forEach { remote ->
                val fingerprint = remote.restoreFingerprint()
                if (medicationIdsByFingerprint.containsKey(fingerprint)) return@forEach

                val insertedId = medicationRepository.addMedication(remote.toMedication())
                medicationIdsByFingerprint[fingerprint] = insertedId
                importedMedications++
            }

            val localLogFingerprints = localLogs.mapTo(mutableSetOf()) { log ->
                val medication = localMedications.firstOrNull { it.id == log.medicationId }
                buildLogFingerprint(medication?.restoreFingerprint(), log.timestamp, log.status.name, log.routineType.name)
            }

            var importedLogs = 0
            val warnings = mutableListOf<String>()
            remoteLogs.forEach { remote ->
                val medicationFingerprint = remote.medicationFingerprint.ifBlank {
                    remoteMedications.firstOrNull { it.medicationId == remote.medicationId }?.restoreFingerprint().orEmpty()
                }

                val localMedicationId = medicationIdsByFingerprint[medicationFingerprint]
                if (localMedicationId == null) {
                    warnings += "Skipped log ${remote.logId} because its medication could not be matched"
                    return@forEach
                }

                val fingerprint = buildLogFingerprint(
                    medicationFingerprint,
                    remote.timestamp,
                    remote.status,
                    remote.routineType
                )
                if (fingerprint in localLogFingerprints) return@forEach

                logRepository.addLog(remote.toLogEntry(localMedicationId))
                localLogFingerprints += fingerprint
                importedLogs++
            }

            val schedulerSummary = reminderRestoreCoordinator.finalizeRestore()
            appDiagnosticsLogger.logInfo(
                TAG,
                "Restore reminder finalization complete",
                mapOf(
                    "schedulerStatus" to schedulerSummary.status,
                    "activeMedicationCount" to schedulerSummary.activeMedicationCount
                )
            )

            if (reminderStateManager.hasActiveReminder()) {
                appDiagnosticsLogger.logInfo(
                    TAG,
                    "Restore completed without touching active reminder state"
                )
            }

            val result = if (warnings.isEmpty()) {
                RestoreResult.Success(importedMedications, importedLogs)
            } else {
                RestoreResult.PartialSuccess(importedMedications, importedLogs, warnings)
            }

            writeRestoreAudit(userId, result)
            restoreStateStore.setLastRestoreResult(
                status = result::class.java.simpleName,
                summary = when (result) {
                    is RestoreResult.Success -> "Restore completed successfully."
                    is RestoreResult.PartialSuccess -> "Restore completed with warnings."
                    is RestoreResult.Failure -> result.reason
                }
            )
            result
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(TAG, "Restore failed", e)
            restoreStateStore.setLastRestoreResult(
                status = RestoreResult.Failure::class.java.simpleName,
                summary = "Could not restore your saved data."
            )
            RestoreResult.Failure("Could not restore your saved data.")
        }
    }

    private suspend fun writeRestoreAudit(userId: String, result: RestoreResult) {
        if (result is RestoreResult.Success &&
            result.medicationsImported == 0 &&
            result.logsImported == 0
        ) {
            return
        }
        val (actionType, summary) = when (result) {
            is RestoreResult.Success -> {
                AuditActionType.RESTORE_COMPLETED to
                    "Restore completed: ${result.medicationsImported} medications and ${result.logsImported} logs imported."
            }
            is RestoreResult.PartialSuccess -> {
                AuditActionType.RESTORE_PARTIAL to
                    "Restore partially completed: ${result.medicationsImported} medications and ${result.logsImported} logs imported."
            }
            is RestoreResult.Failure -> return
        }

        auditedMutationExecutor.execute(
            targetPatientId = userId,
            actionType = actionType,
            targetEntityId = { userId },
            summary = { summary }
        ) { Unit }
    }

    private fun Medication.restoreFingerprint(): String {
        return listOf(
            name.trim().lowercase(),
            dose.trim().lowercase(),
            routineType.name,
            notes.trim().lowercase(),
            createdAt.toString(),
            routineTypesJson.trim(),
            customTimesJson.trim()
        ).joinToString("|")
    }

    private fun MedicationDocument.restoreFingerprint(): String {
        return listOf(
            name.trim().lowercase(),
            dose.trim().lowercase(),
            routineType.trim(),
            notes.trim().lowercase(),
            createdAt.toString(),
            routineTypesJson.trim(),
            customTimesJson.trim()
        ).joinToString("|")
    }

    private fun MedicationDocument.toMedication(): Medication {
        val resolvedRoutine = runCatching { RoutineType.valueOf(routineType) }
            .getOrDefault(RoutineType.BREAKFAST)
        return Medication(
            name = name,
            dose = dose,
            routineType = resolvedRoutine,
            notes = notes,
            isActive = isActive,
            createdAt = createdAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
            routineTypesJson = routineTypesJson,
            customTimesJson = customTimesJson
        )
    }

    private fun LogDocument.toLogEntry(localMedicationId: Long): LogEntry {
        return LogEntry(
            medicationId = localMedicationId,
            timestamp = timestamp,
            status = runCatching { LogStatus.valueOf(status) }.getOrDefault(LogStatus.TAKEN),
            routineType = runCatching { RoutineType.valueOf(routineType) }.getOrDefault(RoutineType.BREAKFAST),
            routineSlotKey = routineSlotKey
        )
    }

    private fun buildLogFingerprint(
        medicationFingerprint: String?,
        timestamp: Long,
        status: String,
        routineType: String
    ): String {
        return listOf(
            medicationFingerprint.orEmpty(),
            timestamp.toString(),
            status,
            routineType
        ).joinToString("|")
    }
}
