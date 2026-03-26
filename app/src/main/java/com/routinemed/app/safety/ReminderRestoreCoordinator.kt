package com.routinemed.app.safety

import com.routinemed.app.data.repository.MedicationRepository
import com.routinemed.app.reminders.ReminderScheduler
import com.routinemed.app.reminders.ReminderStateManager
import javax.inject.Inject
import javax.inject.Singleton

data class ReminderSchedulerHealthSummary(
    val status: String,
    val summary: String,
    val activeMedicationCount: Int,
    val activeReminderState: String,
    val timestamp: Long
)

@Singleton
class ReminderRestoreCoordinator @Inject constructor(
    private val medicationRepository: MedicationRepository,
    private val reminderScheduler: ReminderScheduler,
    private val reminderStateManager: ReminderStateManager,
    private val restoreStateStore: RestoreStateStore,
    private val appDiagnosticsLogger: AppDiagnosticsLogger
) {
    companion object {
        private const val TAG = "ReminderRestore"
    }

    suspend fun finalizeRestore(): ReminderSchedulerHealthSummary {
        return try {
            val allMedications = medicationRepository.getAllMedicationsOnce()
            val activeMedicationIds = allMedications.filter { it.isActive }.map { it.id }.toSet()

            reminderScheduler.cancelAllScheduledReminders(allMedications)
            reminderStateManager.clearRestoreSensitiveState(activeMedicationIds)
            reminderScheduler.scheduleAllActiveMedications()

            val activeReminderState = reminderStateManager.getActiveReminder()?.state?.name ?: "NONE"
            val summary = ReminderSchedulerHealthSummary(
                status = "HEALTHY",
                summary = "Reminder schedules rebuilt from current database state.",
                activeMedicationCount = activeMedicationIds.size,
                activeReminderState = activeReminderState,
                timestamp = System.currentTimeMillis()
            )
            restoreStateStore.setReminderSchedulerHealth(summary)
            summary
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(TAG, "Restore schedule rebuild failed", e)
            val summary = ReminderSchedulerHealthSummary(
                status = "FAILED",
                summary = "Reminder cleanup or reschedule failed.",
                activeMedicationCount = 0,
                activeReminderState = reminderStateManager.currentState().name,
                timestamp = System.currentTimeMillis()
            )
            restoreStateStore.setReminderSchedulerHealth(summary)
            throw e
        }
    }
}
