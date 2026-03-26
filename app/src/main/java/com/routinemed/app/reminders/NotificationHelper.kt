package com.routinemed.app.reminders

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.routinemed.app.R
import com.routinemed.app.ReminderActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        const val CHANNEL_ID_REMINDERS = "medication_reminders"
        const val CHANNEL_ID_ONGOING = "medication_ongoing"
        const val NOTIFICATION_ID_BASE = 1000
        const val NOTIFICATION_ID_ONGOING = 9999

        const val EXTRA_MEDICATION_ID = "medication_id"
        const val EXTRA_ROUTINE_TYPE = "routine_type"
        const val EXTRA_ROUTINE_LABEL = "routine_label"
        const val EXTRA_MEDICATION_NAME = "medication_name"
        const val EXTRA_DOSE = "dose"
    }

    fun createNotificationChannels() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val reminderChannel = NotificationChannel(
            CHANNEL_ID_REMINDERS,
            "Medication Reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts when it is time to take your medication"
            enableVibration(true)
            enableLights(true)
            setBypassDnd(true)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(reminderChannel)

        val ongoingChannel = NotificationChannel(
            CHANNEL_ID_ONGOING,
            "Medication Reminder (Active)",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows while a reminder is waiting for acknowledgement"
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(ongoingChannel)
    }

    fun showReminderNotification(
        medicationId: Long,
        medicationName: String,
        dose: String,
        routineType: String,
        routineLabel: String = routineType
    ) {
        val notificationId = (NOTIFICATION_ID_BASE + medicationId).toInt()

        val fullScreenIntent = Intent(context, ReminderActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_MEDICATION_ID, medicationId)
            putExtra(EXTRA_ROUTINE_TYPE, routineType)
            putExtra(EXTRA_ROUTINE_LABEL, routineLabel)
            putExtra(EXTRA_MEDICATION_NAME, medicationName)
            putExtra(EXTRA_DOSE, dose)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(context, SnoozeReceiver::class.java).apply {
            putExtra(EXTRA_MEDICATION_ID, medicationId)
            putExtra(EXTRA_ROUTINE_TYPE, routineType)
            putExtra(EXTRA_ROUTINE_LABEL, routineLabel)
            putExtra(EXTRA_MEDICATION_NAME, medicationName)
            putExtra(EXTRA_DOSE, dose)
        }
        val snoozePendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 1,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val expandedText = "Take $dose - $routineLabel\nTap to open and confirm."

        val notification = NotificationCompat.Builder(context, CHANNEL_ID_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Time for $medicationName")
            .setContentText("$dose - $routineLabel")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle("Time for $medicationName")
                    .bigText(expandedText)
            )
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setContentIntent(fullScreenPendingIntent)
            .addAction(0, "Snooze 10 min", snoozePendingIntent)
            .setAutoCancel(false)
            .setOngoing(true)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(notificationId, notification)
    }

    fun cancelNotification(medicationId: Long) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel((NOTIFICATION_ID_BASE + medicationId).toInt())
    }

    fun cancelAllNotifications() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancelAll()
    }
}
