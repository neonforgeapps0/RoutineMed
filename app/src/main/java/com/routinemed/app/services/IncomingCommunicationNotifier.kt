package com.routinemed.app.services

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import android.media.AudioAttributes
import android.net.Uri
import androidx.core.app.NotificationCompat
import com.routinemed.app.CaregiverAlertActivity
import com.routinemed.app.MainActivity
import com.routinemed.app.R
import com.routinemed.app.data.preferences.UserPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class IncomingCommunicationNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val userPreferences: UserPreferences
) {
    companion object {
        const val CHANNEL_ID_MESSAGES = "routinemed_messages_v2"
        const val ALERT_CHANNEL_ID = "routinemed_caregiver_alerts_v3"
    }

    fun ensureNotificationChannels() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.deleteNotificationChannel("routinemed_messages")
            manager.deleteNotificationChannel("routinemed_caregiver_alerts")
            manager.deleteNotificationChannel("routinemed_caregiver_alerts_v2")

            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID_MESSAGES,
                    "RoutineMed Messages",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Messages from caregivers"
                    enableVibration(true)
                    enableLights(true)
                    setShowBadge(true)
                    vibrationPattern = longArrayOf(0, 250, 150, 250)
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                    val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    setSound(
                        soundUri,
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_INSTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                }
            )
            manager.createNotificationChannel(
                NotificationChannel(
                    ALERT_CHANNEL_ID,
                    "Caregiver Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Important caregiver support alerts"
                    enableVibration(true)
                    enableLights(true)
                    setShowBadge(true)
                    vibrationPattern = longArrayOf(0, 400, 150, 400, 150, 400)
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                    val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    setSound(
                        soundUri,
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                }
            )
        }
    }

    fun showIncomingMessage(
        senderId: String,
        senderName: String,
        message: String,
        notificationId: Int,
        isUrgentAlert: Boolean = false
    ) {
        CoroutineScope(Dispatchers.IO).launch {
            userPreferences.savePendingCaregiverAlert(
                caregiverId = senderId,
                senderName = senderName,
                message = message,
                isUrgent = isUrgentAlert
            )
        }

        ensureNotificationChannels()
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val contentIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_PATIENT_MESSAGES, true)
            putExtra(MainActivity.EXTRA_OPEN_CAREGIVER_ID, senderId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val fullScreenPendingIntent = if (isUrgentAlert) {
            PendingIntent.getActivity(
                context,
                notificationId + 10_000,
                Intent(context, CaregiverAlertActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(CaregiverAlertActivity.EXTRA_CAREGIVER_ID, senderId)
                    putExtra(CaregiverAlertActivity.EXTRA_SENDER_NAME, senderName)
                    putExtra(CaregiverAlertActivity.EXTRA_MESSAGE, message)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            null
        }

        val channelId = if (isUrgentAlert) ALERT_CHANNEL_ID else CHANNEL_ID_MESSAGES
        val title = if (isUrgentAlert) {
            "Caregiver needs your attention"
        } else {
            senderName.ifBlank { "New message" }
        }
        val notificationText = if (isUrgentAlert) {
            buildString {
                append(message.ifBlank { "Please open RoutineMed to check your caregiver message." })
                append("\nOpen RoutineMed to respond.")
            }
        } else {
            message
        }
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setColor(0xFF0B2A4A.toInt())
            .setColorized(isUrgentAlert)
            .setContentTitle(title)
            .setContentText(notificationText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notificationText))
            .setSubText(if (isUrgentAlert) "Important support alert" else null)
            .setPriority(
                if (isUrgentAlert) NotificationCompat.PRIORITY_MAX
                else NotificationCompat.PRIORITY_HIGH
            )
            .setCategory(
                if (isUrgentAlert) NotificationCompat.CATEGORY_ALARM
                else NotificationCompat.CATEGORY_MESSAGE
            )
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setVibrate(
                if (isUrgentAlert) longArrayOf(0, 400, 150, 400, 150, 400)
                else longArrayOf(0, 250, 150, 250)
            )
            .setOnlyAlertOnce(!isUrgentAlert)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, isUrgentAlert)
            .build()

        manager.notify(notificationId, notification)
    }
}
