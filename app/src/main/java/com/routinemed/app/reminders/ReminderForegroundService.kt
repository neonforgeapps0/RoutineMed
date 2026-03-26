package com.routinemed.app.reminders

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.routinemed.app.R
import com.routinemed.app.ReminderActivity
import com.routinemed.app.data.models.LogStatus
import com.routinemed.app.data.models.RoutineType
import com.routinemed.app.data.remote.AuthService
import com.routinemed.app.data.remote.FirestoreService
import com.routinemed.app.domain.usecases.LogMedicationActionUseCase
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class ReminderForegroundService : Service() {

    @Inject lateinit var notificationHelper: NotificationHelper
    @Inject lateinit var reminderStateManager: ReminderStateManager
    @Inject lateinit var logMedicationActionUseCase: LogMedicationActionUseCase
    @Inject lateinit var authService: AuthService
    @Inject lateinit var firestoreService: FirestoreService
    @Inject lateinit var reminderMissedDoseHandler: ReminderMissedDoseHandler

    private val handler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private var medicationId = -1L
    private var medicationName = "Medication"
    private var dose = ""
    private var routineType = ""
    private var routineLabel = ""
    private var escalationCount = 0
    private var isRecovering = false

    companion object {
        private const val TAG = "ReminderFgService"

        const val NOTIFICATION_ID = 7777
        const val ACTION_STOP = "com.routinemed.app.ACTION_STOP_REMINDER_SERVICE"
        const val ACTION_RECOVER = "com.routinemed.app.ACTION_RECOVER_REMINDER_SERVICE"
        const val EXTRA_CLEAR_STATE = "extra_clear_state"

        private const val ESCALATION_INTERVAL_MS = 5 * 60 * 1000L
        private const val HEARTBEAT_INTERVAL_MS = 60 * 1000L
        const val MAX_ESCALATIONS = 3
        const val HARD_TIMEOUT_MS = 90 * 60 * 1000L
        private const val WAKE_LOCK_TIMEOUT_MS = 30 * 60 * 1000L

        fun buildStartIntent(context: Context, sourceIntent: Intent) =
            Intent(context, ReminderForegroundService::class.java).also { serviceIntent ->
                sourceIntent.extras?.let { serviceIntent.putExtras(it) }
            }

        fun buildRecoveryIntent(context: Context) =
            Intent(context, ReminderForegroundService::class.java).apply {
                action = ACTION_RECOVER
            }

        fun buildStopIntent(context: Context, clearState: Boolean = false) =
            Intent(context, ReminderForegroundService::class.java).apply {
                action = ACTION_STOP
                putExtra(EXTRA_CLEAR_STATE, clearState)
            }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            Log.d(TAG, "Stop action received")
            completeReminder(clearState = intent.getBooleanExtra(EXTRA_CLEAR_STATE, false))
            return START_NOT_STICKY
        }

        if (intent?.action == ACTION_RECOVER) {
            Log.w(TAG, "Recovery action received")
            return try {
                if (recoverActiveReminder()) START_STICKY else START_NOT_STICKY
            } catch (e: Exception) {
                Log.e(TAG, "Recovery crashed, clearing broken reminder state", e)
                showRecoveryFallbackNotification()
                reminderStateManager.clearActiveReminder()
                shutdown()
                START_NOT_STICKY
            }
        }

        if (intent == null) {
            Log.w(TAG, "Null intent received, attempting START_STICKY recovery")
            return try {
                if (recoverActiveReminder()) START_STICKY else START_NOT_STICKY
            } catch (e: Exception) {
                Log.e(TAG, "Null-intent recovery crashed, clearing broken reminder state", e)
                showRecoveryFallbackNotification()
                reminderStateManager.clearActiveReminder()
                shutdown()
                START_NOT_STICKY
            }
        }

        return try {
            medicationId = intent.getLongExtra(NotificationHelper.EXTRA_MEDICATION_ID, -1L)
            medicationName = intent.getStringExtra(NotificationHelper.EXTRA_MEDICATION_NAME) ?: "Medication"
            dose = intent.getStringExtra(NotificationHelper.EXTRA_DOSE) ?: ""
            routineType = intent.getStringExtra(NotificationHelper.EXTRA_ROUTINE_TYPE) ?: ""
            routineLabel = intent.getStringExtra(NotificationHelper.EXTRA_ROUTINE_LABEL) ?: routineType
            escalationCount = 0
            isRecovering = false

            reminderStateManager.setActiveReminder(
                medicationId = medicationId,
                medicationName = medicationName,
                dose = dose,
                routineType = routineType,
                routineLabel = routineLabel
            )
            reminderStateManager.touchServiceHeartbeat()

            acquireWakeLock()
            startForegroundNotification()
            startAlertSound()
            startVibration(escalated = false)
            scheduleHeartbeat()
            scheduleNextEscalation()

            Log.d(TAG, "Started for '$medicationName' (id=$medicationId)")
            START_STICKY
        } catch (e: Exception) {
            Log.e(TAG, "Foreground reminder startup crashed, falling back to standard notification", e)
            showNotificationFallback(
                medicationId = intent.getLongExtra(NotificationHelper.EXTRA_MEDICATION_ID, -1L),
                medicationName = intent.getStringExtra(NotificationHelper.EXTRA_MEDICATION_NAME) ?: "Medication",
                dose = intent.getStringExtra(NotificationHelper.EXTRA_DOSE) ?: "",
                routineType = intent.getStringExtra(NotificationHelper.EXTRA_ROUTINE_TYPE) ?: "",
                routineLabel = intent.getStringExtra(NotificationHelper.EXTRA_ROUTINE_LABEL)
                    ?: (intent.getStringExtra(NotificationHelper.EXTRA_ROUTINE_TYPE) ?: "")
            )
            reminderStateManager.clearActiveReminder()
            shutdown()
            START_NOT_STICKY
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        stopAlertSound()
        stopVibration()
        releaseWakeLock()
        serviceScope.cancel()
        Log.d(TAG, "Destroyed for '$medicationName' (state=${reminderStateManager.currentState()})")
        super.onDestroy()
    }

    private fun recoverActiveReminder(): Boolean {
        val state = reminderStateManager.getActiveReminder()
        if (state == null) {
            Log.w(TAG, "No recoverable ACTIVE reminder found")
            shutdown()
            return false
        }

        if (state.state.isTerminal || state.isCompleted) {
            Log.w(TAG, "Found terminal reminder state during recovery, clearing it")
            completeReminder(clearState = true)
            return false
        }

        if (state.state != ReminderLifecycleState.ACTIVE) {
            Log.w(TAG, "Reminder state is ${state.state}, not recovering service")
            shutdown()
            return false
        }

        if (isRecovering) return true
        isRecovering = true

        medicationId = state.medicationId
        medicationName = state.medicationName
        dose = state.dose
        routineType = state.routineType
        routineLabel = state.routineLabel
        escalationCount = state.escalationCount

        reminderStateManager.touchServiceHeartbeat()
        acquireWakeLock()
        startForegroundNotification()
        startAlertSound()
        startVibration(escalated = escalationCount >= 2)
        scheduleHeartbeat()

        val nextTriggerTime =
            state.reminderStartTime + ((state.escalationCount + 1) * ESCALATION_INTERVAL_MS)
        val delay = (nextTriggerTime - System.currentTimeMillis()).coerceAtLeast(0L)
        scheduleNextEscalation(delay)

        Log.d(TAG, "Recovered '$medicationName' at escalation $escalationCount")
        return true
    }

    private val escalationRunnable = Runnable {
        escalationCount = reminderStateManager.incrementEscalation()
        reminderStateManager.touchServiceHeartbeat()
        Log.d(TAG, "Escalation $escalationCount/$MAX_ESCALATIONS for '$medicationName'")

        if (escalationCount > MAX_ESCALATIONS) {
            Log.w(TAG, "Max escalations reached, marking dose MISSED")
            handleMissedDose()
            return@Runnable
        }

        val notificationManager =
            getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(NOTIFICATION_ID, buildNotification(escalationCount))

        stopAlertSound()
        startAlertSound()
        stopVibration()
        startVibration(escalated = escalationCount >= 2)

        scheduleNextEscalation()
    }

    private val heartbeatRunnable = object : Runnable {
        override fun run() {
            reminderStateManager.touchServiceHeartbeat()
            if (hasExceededHardTimeout()) {
                Log.w(TAG, "Hard timeout reached while service heartbeat was running")
                serviceScope.launch {
                    val completed = reminderMissedDoseHandler.completeAsMissedIfNeeded(
                        source = "foreground_service_hard_timeout"
                    )
                    if (completed) {
                        handler.post { completeReminder(clearState = false) }
                    }
                }
                return
            }
            Log.v(TAG, "Heartbeat refreshed for '$medicationName'")
            handler.postDelayed(this, HEARTBEAT_INTERVAL_MS)
        }
    }

    private fun scheduleHeartbeat() {
        handler.removeCallbacks(heartbeatRunnable)
        handler.postDelayed(heartbeatRunnable, HEARTBEAT_INTERVAL_MS)
    }

    private fun scheduleNextEscalation(delayMs: Long = ESCALATION_INTERVAL_MS) {
        handler.removeCallbacks(escalationRunnable)
        handler.postDelayed(escalationRunnable, delayMs)
    }

    private fun handleMissedDose() {
        serviceScope.launch {
            try {
                reminderMissedDoseHandler.completeAsMissedIfNeeded(
                    source = "foreground_service_escalation_limit"
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error handling missed dose", e)
            } finally {
                handler.post {
                    completeReminder(clearState = true)
                }
            }
        }
    }

    private fun startForegroundNotification() {
        notificationHelper.cancelNotification(medicationId)
        startForeground(NOTIFICATION_ID, buildNotification(escalationCount))
    }

    private fun buildNotification(escalation: Int): Notification {
        val tapIntent = Intent(this, ReminderActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(NotificationHelper.EXTRA_MEDICATION_ID, medicationId)
            putExtra(NotificationHelper.EXTRA_ROUTINE_TYPE, routineType)
            putExtra(NotificationHelper.EXTRA_ROUTINE_LABEL, routineLabel)
            putExtra(NotificationHelper.EXTRA_MEDICATION_NAME, medicationName)
            putExtra(NotificationHelper.EXTRA_DOSE, dose)
        }
        val tapPending = PendingIntent.getActivity(
            this,
            medicationId.toInt(),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val titlePrefix = when {
            escalation >= 2 -> "URGENT - "
            escalation == 1 -> "Reminder - "
            else -> ""
        }

        val attemptNote = if (escalation > 0) {
            "\nThis is reminder ${escalation + 1} of ${MAX_ESCALATIONS + 1}."
        } else {
            ""
        }

        val expandedBody = "Take $dose - $routineLabel$attemptNote\nTap to open and confirm."

        return NotificationCompat.Builder(this, NotificationHelper.CHANNEL_ID_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("${titlePrefix}Time for $medicationName")
            .setContentText("$dose - $routineLabel")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle("${titlePrefix}Time for $medicationName")
                    .bigText(expandedBody)
            )
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(tapPending, true)
            .setContentIntent(tapPending)
            .setOngoing(true)
            .setAutoCancel(false)
            .build()
    }

    private fun acquireWakeLock() {
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "routinemed:reminder_$medicationId"
        ).also { it.acquire(WAKE_LOCK_TIMEOUT_MS) }
    }

    private fun releaseWakeLock() {
        wakeLock?.let {
            if (it.isHeld) it.release()
        }
        wakeLock = null
    }

    private fun startAlertSound() {
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ringtone = RingtoneManager.getRingtone(this, uri)
            ringtone?.audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            ringtone?.isLooping = true
            ringtone?.play()
        } catch (e: Exception) {
            Log.w(TAG, "Could not play alarm sound", e)
        }
    }

    private fun stopAlertSound() {
        ringtone?.stop()
        ringtone = null
    }

    private fun startVibration(escalated: Boolean) {
        try {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }

            val pattern = if (escalated) {
                longArrayOf(0, 1000, 200, 1000, 200)
            } else {
                longArrayOf(0, 800, 400)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, 0)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not vibrate", e)
        }
    }

    private fun stopVibration() {
        vibrator?.cancel()
        vibrator = null
    }

    private fun completeReminder(clearState: Boolean) {
        if (clearState) {
            reminderStateManager.clearActiveReminder()
            reminderStateManager.consumePendingReminder()?.let { pending ->
                runCatching {
                    notificationHelper.showReminderNotification(
                        medicationId = pending.medicationId,
                        medicationName = pending.medicationName,
                        dose = pending.dose,
                        routineType = pending.routineType,
                        routineLabel = pending.routineLabel
                    )
                    val pendingIntent = Intent(this, ReminderForegroundService::class.java).apply {
                        putExtra(NotificationHelper.EXTRA_MEDICATION_ID, pending.medicationId)
                        putExtra(NotificationHelper.EXTRA_MEDICATION_NAME, pending.medicationName)
                        putExtra(NotificationHelper.EXTRA_DOSE, pending.dose)
                        putExtra(NotificationHelper.EXTRA_ROUTINE_TYPE, pending.routineType)
                        putExtra(NotificationHelper.EXTRA_ROUTINE_LABEL, pending.routineLabel)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        startForegroundService(pendingIntent)
                    } else {
                        startService(pendingIntent)
                    }
                    Log.d(TAG, "Launched queued reminder for '${pending.medicationName}'")
                }.onFailure { error ->
                    Log.e(TAG, "Failed to launch queued reminder", error)
                }
            }
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun shutdown() {
        completeReminder(clearState = false)
    }

    private fun hasExceededHardTimeout(): Boolean {
        val active = reminderStateManager.getActiveReminder() ?: return false
        return (System.currentTimeMillis() - active.reminderStartTime) >= HARD_TIMEOUT_MS
    }

    private fun showRecoveryFallbackNotification() {
        val active = reminderStateManager.getActiveReminder() ?: return
        showNotificationFallback(
            medicationId = active.medicationId,
            medicationName = active.medicationName,
            dose = active.dose,
            routineType = active.routineType,
            routineLabel = active.routineLabel
        )
    }

    private fun showNotificationFallback(
        medicationId: Long,
        medicationName: String,
        dose: String,
        routineType: String,
        routineLabel: String
    ) {
        if (medicationId < 0L) return
        runCatching {
            notificationHelper.showReminderNotification(
                medicationId = medicationId,
                medicationName = medicationName,
                dose = dose,
                routineType = routineType,
                routineLabel = routineLabel
            )
        }.onFailure {
            Log.e(TAG, "Fallback notification also failed", it)
        }
    }
}
