package com.routinemed.app.safety

import com.routinemed.app.data.models.Medication
import com.routinemed.app.data.models.RoutineType
import com.routinemed.app.data.remote.FirestoreService
import com.routinemed.app.data.remote.models.MedicationDocument
import com.routinemed.app.data.repository.MedicationRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RemoteMedicationMirrorCoordinator @Inject constructor(
    private val firestoreService: FirestoreService,
    private val medicationRepository: MedicationRepository,
    private val reminderRestoreCoordinator: ReminderRestoreCoordinator,
    private val appDiagnosticsLogger: AppDiagnosticsLogger
) {
    companion object {
        private const val TAG = "MedicationMirror"
    }

    suspend fun syncFromRemote(userId: String): Boolean {
        val remoteDocuments = firestoreService.getAllMedicationDocuments(userId)
        return applyRemoteSnapshot(userId, remoteDocuments)
    }

    suspend fun applyRemoteSnapshot(userId: String, remoteDocuments: List<MedicationDocument>): Boolean {
        val localById = medicationRepository.getAllMedicationsOnce().associateBy { it.id }
        var changed = false

        remoteDocuments.forEach { remote ->
            val localId = remote.medicationId.toLongOrNull() ?: return@forEach
            val existing = localById[localId]
            if (!remote.isActive) {
                if (existing?.isActive == true) {
                    medicationRepository.deleteMedication(existing)
                    changed = true
                }
                return@forEach
            }
            if (existing?.isActive == false) {
                appDiagnosticsLogger.logInfo(
                    TAG,
                    "Skipping stale remote medication resurrection over local inactive record",
                    mapOf("userId" to userId, "medicationId" to remote.medicationId)
                )
                return@forEach
            }
            val merged = remote.toLocalMedication(existing)
            if (existing != merged) {
                medicationRepository.upsertMedication(merged)
                changed = true
            }
        }

        if (changed) {
            reminderRestoreCoordinator.finalizeRestore()
            appDiagnosticsLogger.logInfo(
                TAG,
                "Applied remote medication mirror to local database",
                mapOf("userId" to userId, "remoteCount" to remoteDocuments.size)
            )
        }
        return changed
    }

    private fun MedicationDocument.toLocalMedication(existing: Medication?): Medication {
        val resolvedRoutine = runCatching { RoutineType.valueOf(routineType) }
            .getOrDefault(RoutineType.BREAKFAST)
        return Medication(
            id = medicationId.toLongOrNull() ?: existing?.id ?: 0L,
            name = name,
            dose = dose,
            routineType = resolvedRoutine,
            notes = notes,
            isActive = isActive,
            createdAt = createdAt.takeIf { it > 0L } ?: existing?.createdAt ?: System.currentTimeMillis(),
            photoPath = existing?.photoPath,
            routineTypesJson = routineTypesJson,
            customTimesJson = customTimesJson
        )
    }
}
