package com.routinemed.app.reminders

import android.app.NotificationManager
import android.content.Context
import android.util.Log
import com.routinemed.app.data.models.LogStatus
import com.routinemed.app.data.models.RoutineType
import com.routinemed.app.data.remote.AuthService
import com.routinemed.app.data.remote.FirestoreService
import com.routinemed.app.domain.usecases.LogMedicationActionUseCase
import com.routinemed.app.safety.AppDiagnosticsLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReminderMissedDoseHandler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val reminderStateManager: ReminderStateManager,
    private val logMedicationActionUseCase: LogMedicationActionUseCase,
    private val authService: AuthService,
    private val firestoreService: FirestoreService,
    private val notificationHelper: NotificationHelper,
    private val appDiagnosticsLogger: AppDiagnosticsLogger
) {
    companion object {
        private const val TAG = "ReminderMissedHandler"
    }

    suspend fun completeAsMissedIfNeeded(
        source: String,
        activeState: ReminderStateManager.ActiveReminderState? = reminderStateManager.getActiveReminder()
    ): Boolean {
        val latest = activeState ?: return false
        if (latest.state.isTerminal || latest.isCompleted) {
            Log.d(TAG, "Skipped MISSED completion from $source because reminder is already terminal")
            appDiagnosticsLogger.logInfo(
                TAG,
                "Reminder completion skipped because reminder was already terminal",
                mapOf("source" to source, "reminderId" to latest.reminderId)
            )
            return false
        }

        appDiagnosticsLogger.logInfo(
            TAG,
            "Reminder completion path selected",
            mapOf(
                "source" to source,
                "reminderId" to latest.reminderId,
                "medicationId" to latest.medicationId,
                "completion" to ReminderLifecycleState.COMPLETED_MISSED.name
            )
        )

        reminderStateManager.transitionTo(ReminderLifecycleState.COMPLETED_MISSED)
        reminderStateManager.markCompleted()

        val resolvedRoutineType = try {
            RoutineType.valueOf(latest.routineType)
        } catch (_: IllegalArgumentException) {
            RoutineType.CUSTOM
        }

        logMedicationActionUseCase(latest.medicationId, resolvedRoutineType, LogStatus.MISSED)
        Log.w(TAG, "MISSED log written from $source for '${latest.medicationName}'")

        if (!reminderStateManager.wasCaregiverAlertSent()) {
            val patientId = authService.userId
            if (patientId != null) {
                val userDoc = firestoreService.getUser(patientId)
                val caregivers = userDoc?.linkedCaregivers ?: emptyList()
                if (caregivers.isEmpty()) {
                    appDiagnosticsLogger.logInfo(
                        TAG,
                        "Caregiver alert skipped because no linked caregivers were found",
                        mapOf("source" to source, "patientId" to patientId)
                    )
                }
                caregivers.forEach { caregiverId ->
                    firestoreService.sendPendingAlert(caregiverId, patientId, latest.medicationName)
                    appDiagnosticsLogger.logInfo(
                        TAG,
                        "Caregiver alert attempt completed",
                        mapOf(
                            "source" to source,
                            "caregiverId" to caregiverId,
                            "patientId" to patientId,
                            "medicationName" to latest.medicationName
                        )
                    )
                    Log.d(TAG, "Caregiver alert sent from $source to $caregiverId")
                }
                reminderStateManager.setCaregiverAlertSent()
            } else {
                Log.d(TAG, "No signed-in user, caregiver alerts skipped for $source")
                appDiagnosticsLogger.logWarning(
                    TAG,
                    "Caregiver alert skipped because no signed-in patient was available",
                    mapOf("source" to source, "medicationId" to latest.medicationId)
                )
            }
        } else {
            appDiagnosticsLogger.logInfo(
                TAG,
                "Caregiver alert skipped because it was already sent",
                mapOf("source" to source, "reminderId" to latest.reminderId)
            )
        }

        stopReminderSurface(latest.medicationId)
        reminderStateManager.clearActiveReminder()
        return true
    }

    private fun stopReminderSurface(medicationId: Long) {
        runCatching {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.cancel(ReminderForegroundService.NOTIFICATION_ID)
            notificationHelper.cancelNotification(medicationId)
            context.stopService(ReminderForegroundService.buildStopIntent(context, clearState = false))
        }.onFailure {
            Log.w(TAG, "Could not fully clear reminder UI after MISSED completion", it)
        }
    }
}
