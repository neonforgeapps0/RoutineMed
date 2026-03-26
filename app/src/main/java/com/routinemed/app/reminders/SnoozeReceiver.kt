package com.routinemed.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.routinemed.app.data.models.LogEntry
import com.routinemed.app.data.models.LogStatus
import com.routinemed.app.data.models.RoutineType
import com.routinemed.app.data.remote.AuthService
import com.routinemed.app.data.remote.FirestoreService
import com.routinemed.app.data.repository.LogRepository
import com.routinemed.app.data.repository.MedicationRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Max number of snoozes TODAY before the dose is automatically marked MISSED. */
private const val MAX_SNOOZES = 3

@AndroidEntryPoint
class SnoozeReceiver : BroadcastReceiver() {

    @Inject lateinit var notificationHelper: NotificationHelper
    @Inject lateinit var reminderScheduler: ReminderScheduler
    @Inject lateinit var reminderStateManager: ReminderStateManager
    @Inject lateinit var medicationRepository: MedicationRepository
    @Inject lateinit var logRepository: LogRepository
    @Inject lateinit var authService: AuthService
    @Inject lateinit var firestoreService: FirestoreService

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    companion object {
        private const val TAG = "SnoozeReceiver"
        private const val DEFAULT_SNOOZE_MINUTES = 10
    }

    override fun onReceive(context: Context, intent: Intent) {
        val medicationId    = intent.getLongExtra(NotificationHelper.EXTRA_MEDICATION_ID, -1L)
        val routineTypeName = intent.getStringExtra(NotificationHelper.EXTRA_ROUTINE_TYPE) ?: return

        if (medicationId < 0) return

        Log.d(TAG, "Snooze received for medicationId=$medicationId")

        // Stop the foreground service (sound/vibration/notification) immediately
        val stopIntent = ReminderForegroundService.buildStopIntent(context)
        context.stopService(stopIntent)

        // Cancel any lingering standalone notification too
        notificationHelper.cancelNotification(medicationId)

        // Transition state to SNOOZED
        reminderStateManager.transitionTo(ReminderLifecycleState.SNOOZED)

        scope.launch {
            val routineType = try {
                RoutineType.valueOf(routineTypeName)
            } catch (e: IllegalArgumentException) {
                RoutineType.CUSTOM
            }

            // Count how many times this medication has been snoozed TODAY only
            val todaySnoozeCount = logRepository.countTodaySnoozesForMedication(medicationId)

            if (todaySnoozeCount >= MAX_SNOOZES) {
                // Escalation: mark as MISSED and alert caregivers (once only)
                logRepository.addLog(
                    LogEntry(medicationId = medicationId, routineType = routineType, status = LogStatus.MISSED)
                )
                reminderStateManager.transitionTo(ReminderLifecycleState.COMPLETED_MISSED)

                if (!reminderStateManager.wasCaregiverAlertSent()) {
                    val medication = medicationRepository.getMedicationById(medicationId)
                    val patientId  = authService.userId
                    if (medication != null && patientId != null) {
                        val userDoc = firestoreService.getUser(patientId)
                        userDoc?.linkedCaregivers?.forEach { caregiverId ->
                            firestoreService.sendPendingAlert(caregiverId, patientId, medication.name)
                            Log.d(TAG, "Caregiver alert sent to $caregiverId for '${medication.name}'")
                        }
                        reminderStateManager.setCaregiverAlertSent()
                    }
                } else {
                    Log.d(TAG, "Caregiver alert already sent — skipping duplicate for medicationId=$medicationId")
                }

                reminderStateManager.clearActiveReminder()
                Log.w(TAG, "Escalated to MISSED after $MAX_SNOOZES snoozes for medicationId=$medicationId")
            } else {
                // Normal snooze — log it and re-schedule
                logRepository.addLog(
                    LogEntry(medicationId = medicationId, routineType = routineType, status = LogStatus.SNOOZED)
                )
                val medication = medicationRepository.getMedicationById(medicationId) ?: run {
                    Log.w(TAG, "Medication $medicationId not found — cannot reschedule snooze")
                    reminderStateManager.clearActiveReminder()
                    return@launch
                }
                reminderScheduler.scheduleSnooze(medication, routineType, DEFAULT_SNOOZE_MINUTES)
                Log.d(TAG, "Snoozed '${medication.name}' for $DEFAULT_SNOOZE_MINUTES min (snooze #${todaySnoozeCount + 1} today)")
            }
        }
    }
}
