package com.routinemed.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class AlarmReceiver : BroadcastReceiver() {

    @Inject lateinit var notificationHelper: NotificationHelper
    @Inject lateinit var reminderScheduler: ReminderScheduler
    @Inject lateinit var reminderStateManager: ReminderStateManager

    companion object {
        private const val TAG = "AlarmReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        Log.d(TAG, "Alarm received: ${intent.action}")

        val medicationId = intent.getLongExtra(NotificationHelper.EXTRA_MEDICATION_ID, -1L)
        val routineType = intent.getStringExtra(NotificationHelper.EXTRA_ROUTINE_TYPE) ?: return
        val routineLabel = intent.getStringExtra(NotificationHelper.EXTRA_ROUTINE_LABEL) ?: routineType
        val medicationName = intent.getStringExtra(NotificationHelper.EXTRA_MEDICATION_NAME) ?: return
        val dose = intent.getStringExtra(NotificationHelper.EXTRA_DOSE) ?: return
        val reminderId = "$medicationId:$routineType:$routineLabel"

        if (medicationId < 0) {
            Log.e(TAG, "Invalid medication id in alarm intent")
            return
        }

        if (!reminderStateManager.tryActivateReminder(
                reminderId = reminderId,
                medicationId = medicationId,
                medicationName = medicationName,
                dose = dose,
                routineType = routineType,
                routineLabel = routineLabel
            )
        ) {
            Log.w(TAG, "Duplicate alarm dropped for reminderId=$reminderId")
            return
        }

        reminderStateManager.markAlarmFired(medicationId)
        notificationHelper.showReminderNotification(
            medicationId = medicationId,
            medicationName = medicationName,
            dose = dose,
            routineType = routineType,
            routineLabel = routineLabel
        )

        val serviceIntent = ReminderForegroundService.buildStartIntent(context, intent)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent)
            } else {
                context.startService(serviceIntent)
            }
        } catch (e: Exception) {
            reminderStateManager.clearActiveReminder()
            Log.e(TAG, "Failed to start foreground service for reminderId=$reminderId", e)
            return
        }

        Log.d(TAG, "Foreground service started for '$medicationName' (id=$medicationId, label='$routineLabel')")
        rescheduleNextDay(context, medicationId, routineType)
    }

    private fun rescheduleNextDay(
        context: Context,
        medicationId: Long,
        routineType: String
    ) {
        val data = androidx.work.workDataOf(
            ReminderWorker.KEY_MEDICATION_ID to medicationId,
            ReminderWorker.KEY_ROUTINE_TYPE to routineType
        )
        val rescheduleWork = androidx.work.OneTimeWorkRequestBuilder<RescheduleWorker>()
            .setInputData(data)
            .build()
        androidx.work.WorkManager.getInstance(context).enqueue(rescheduleWork)
        Log.d(TAG, "Enqueued reschedule work for medicationId=$medicationId")
    }
}
