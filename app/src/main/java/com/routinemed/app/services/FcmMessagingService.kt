package com.routinemed.app.services

import android.app.NotificationChannel
import android.app.NotificationManager
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.routinemed.app.data.remote.AuthService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class FcmMessagingService : FirebaseMessagingService() {

    @Inject lateinit var authService: AuthService
    @Inject lateinit var notifier: IncomingCommunicationNotifier

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        // Persist the refreshed token to Firestore so caregivers can reach this device
        val userId = authService.userId ?: return
        CoroutineScope(Dispatchers.IO).launch {
            authService.saveFcmToken(userId, token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val senderId = message.data["senderId"].orEmpty()
        val senderName = message.data["senderName"]
            ?: message.notification?.title
            ?: "RoutineMed"
        val body = message.data["body"]
            ?: message.notification?.body
            ?: ""
        val isUrgentAlert = message.data["isUrgentAlert"] == "true"
        val notificationId = message.data["messageId"]?.hashCode()
            ?: System.currentTimeMillis().toInt()

        notifier.showIncomingMessage(
            senderId = senderId,
            senderName = senderName,
            message = body,
            notificationId = notificationId,
            isUrgentAlert = isUrgentAlert
        )
    }
}
