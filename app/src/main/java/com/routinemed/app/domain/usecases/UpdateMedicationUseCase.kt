package com.routinemed.app.domain.usecases

import com.routinemed.app.data.models.Medication
import com.routinemed.app.data.remote.AuthService
import com.routinemed.app.data.remote.FirestoreService
import com.routinemed.app.data.remote.models.AuditActionType
import com.routinemed.app.data.repository.MedicationRepository
import com.routinemed.app.data.sync.SyncManager
import com.routinemed.app.reminders.ReminderScheduler
import com.routinemed.app.safety.AppDiagnosticsLogger
import com.routinemed.app.safety.AuditedMutationExecutor
import javax.inject.Inject

class UpdateMedicationUseCase @Inject constructor(
    private val medicationRepository: MedicationRepository,
    private val reminderScheduler: ReminderScheduler,
    private val authService: AuthService,
    private val firestoreService: FirestoreService,
    private val syncManager: SyncManager,
    private val appDiagnosticsLogger: AppDiagnosticsLogger,
    private val auditedMutationExecutor: AuditedMutationExecutor
) {
    suspend operator fun invoke(medication: Medication) {
        val userId = authService.userId ?: throw IllegalStateException("No signed-in user")
        auditedMutationExecutor.execute(
            targetPatientId = userId,
            actionType = AuditActionType.MEDICATION_EDITED,
            targetEntityId = { medication.id.toString() },
            summary = { "Medication '${medication.name}' was updated." }
        ) {
            try {
                reminderScheduler.cancelForMedication(medication)
            } catch (e: Exception) {
                appDiagnosticsLogger.logFailure(
                    "MedicationUseCase",
                    "Failed to cancel reminder before medication update",
                    e,
                    mapOf("medicationId" to medication.id)
                )
            }
            medicationRepository.updateMedication(medication)
            try {
                firestoreService.syncMedication(userId, medication)
                firestoreService.updateActiveMedicationCount(
                    userId,
                    medicationRepository.getAllActiveMedicationsOnce().size
                )
                syncManager.triggerImmediateSync()
            } catch (_: Exception) {
                // Sync failures are already logged in FirestoreService.
            }
            try {
                reminderScheduler.scheduleForMedication(medication)
            } catch (e: Exception) {
                appDiagnosticsLogger.logFailure(
                    "MedicationUseCase",
                    "Failed to reschedule reminder after medication update",
                    e,
                    mapOf("medicationId" to medication.id)
                )
            }
        }
    }
}
