package com.routinemed.app.domain.usecases

import com.routinemed.app.data.models.Medication
import com.routinemed.app.data.models.RoutineType
import com.routinemed.app.data.remote.AuthService
import com.routinemed.app.data.remote.FirestoreService
import com.routinemed.app.data.remote.models.AuditActionType
import com.routinemed.app.data.repository.MedicationRepository
import com.routinemed.app.data.sync.SyncManager
import com.routinemed.app.reminders.ReminderScheduler
import com.routinemed.app.safety.AppDiagnosticsLogger
import com.routinemed.app.safety.AuditedMutationExecutor
import org.json.JSONArray
import javax.inject.Inject

class DeleteMedicationUseCase @Inject constructor(
    private val medicationRepository: MedicationRepository,
    private val reminderScheduler: ReminderScheduler,
    private val authService: AuthService,
    private val firestoreService: FirestoreService,
    private val syncManager: SyncManager,
    private val appDiagnosticsLogger: AppDiagnosticsLogger,
    private val auditedMutationExecutor: AuditedMutationExecutor
) {
    suspend operator fun invoke(scheduledMedication: ScheduledMedication) {
        val userId = authService.userId ?: throw IllegalStateException("No signed-in user")
        val medication = scheduledMedication.medication
        val selectedRoutineTypes = medication.selectedRoutineTypes()

        appDiagnosticsLogger.logInfo(
            "MedicationDelete",
            "Delete requested from schedule",
            mapOf(
                "userId" to userId,
                "medicationId" to medication.id,
                "medicationName" to medication.name,
                "activeRoutineType" to scheduledMedication.activeRoutineType.name,
                "selectedRoutineCount" to selectedRoutineTypes.size
            )
        )

        if (selectedRoutineTypes.size <= 1 || scheduledMedication.activeRoutineType !in selectedRoutineTypes) {
            deleteWholeMedication(userId, medication)
            return
        }

        val updatedMedication = removeRoutineSlot(medication, scheduledMedication.activeRoutineType)
        auditedMutationExecutor.execute(
            targetPatientId = userId,
            actionType = AuditActionType.ROUTINE_CHANGED,
            targetEntityId = { updatedMedication.id.toString() },
            summary = {
                "${scheduledMedication.activeRoutineType.displayName} was removed from '${updatedMedication.name}'."
            }
        ) {
            try {
                reminderScheduler.cancelForMedication(medication)
            } catch (e: Exception) {
                appDiagnosticsLogger.logFailure(
                    "MedicationUseCase",
                    "Failed to cancel reminders before removing one routine slot",
                    e,
                    mapOf(
                        "medicationId" to medication.id,
                        "routineType" to scheduledMedication.activeRoutineType.name
                    )
                )
            }

            medicationRepository.updateMedication(updatedMedication)

            try {
                reminderScheduler.scheduleForMedication(updatedMedication)
            } catch (e: Exception) {
                appDiagnosticsLogger.logFailure(
                    "MedicationUseCase",
                    "Failed to reschedule reminders after removing one routine slot",
                    e,
                    mapOf(
                        "medicationId" to medication.id,
                        "routineType" to scheduledMedication.activeRoutineType.name
                    )
                )
            }

            try {
                firestoreService.syncMedication(userId, updatedMedication)
                firestoreService.updateActiveMedicationCount(
                    userId,
                    medicationRepository.getAllActiveMedicationsOnce().size
                )
                syncManager.triggerImmediateSync()
            } catch (_: Exception) {
                // Sync failures are already logged in FirestoreService.
            }

            updatedMedication
        }
    }

    suspend fun deleteWholeMedication(medication: Medication) {
        val userId = authService.userId ?: throw IllegalStateException("No signed-in user")
        deleteWholeMedication(userId, medication)
    }

    private suspend fun deleteWholeMedication(userId: String, medication: Medication) {
        auditedMutationExecutor.execute(
            targetPatientId = userId,
            actionType = AuditActionType.MEDICATION_DELETED,
            targetEntityId = { medication.id.toString() },
            summary = { "Medication '${medication.name}' was deleted." },
            auditFailureIsFatal = false
        ) {
            appDiagnosticsLogger.logInfo(
                "MedicationDelete",
                "Deleting whole medication",
                mapOf(
                    "userId" to userId,
                    "medicationId" to medication.id,
                    "medicationName" to medication.name
                )
            )
            try {
                reminderScheduler.cancelForMedication(medication)
            } catch (e: Exception) {
                appDiagnosticsLogger.logFailure(
                    "MedicationUseCase",
                    "Failed to cancel reminder before medication delete",
                    e,
                    mapOf("medicationId" to medication.id)
                )
            }
            medicationRepository.deleteMedication(medication)
            try {
                firestoreService.removeRemoteMedicationDocument(userId, medication.id.toString())
            } catch (_: Exception) {
                // Sync failures are already logged in FirestoreService.
            }
            firestoreService.updateActiveMedicationCount(
                userId,
                medicationRepository.getAllActiveMedicationsOnce().size
            )
            appDiagnosticsLogger.logInfo(
                "MedicationDelete",
                "Local medication soft delete applied",
                mapOf(
                    "userId" to userId,
                    "medicationId" to medication.id
                )
            )
            syncManager.triggerImmediateSync()
            medication
        }
    }

    private fun removeRoutineSlot(medication: Medication, routineTypeToRemove: RoutineType): Medication {
        val remainingRoutineTypes = medication.selectedRoutineTypes()
            .filterNot { it == routineTypeToRemove }

        val nextPrimaryRoutine = remainingRoutineTypes.firstOrNull() ?: medication.routineType
        val routineTypesJson = if (remainingRoutineTypes.size <= 1) {
            ""
        } else {
            JSONArray().apply {
                remainingRoutineTypes.forEach { put(it.name) }
            }.toString()
        }

        return medication.copy(
            routineType = nextPrimaryRoutine,
            routineTypesJson = routineTypesJson,
            customTimesJson = if (routineTypeToRemove == RoutineType.CUSTOM) "" else medication.customTimesJson
        )
    }
}
