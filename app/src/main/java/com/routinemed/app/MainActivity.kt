package com.routinemed.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.routinemed.app.data.preferences.UserPreferences
import com.routinemed.app.data.remote.AuthService
import com.routinemed.app.data.repository.MedicationRepository
import com.routinemed.app.data.sync.SyncManager
import com.google.firebase.messaging.FirebaseMessaging
import com.routinemed.app.reminders.LaunchReminderRecoveryHelper
import com.routinemed.app.reminders.ReminderScheduler
import com.routinemed.app.reminders.ReminderForegroundService
import com.routinemed.app.reminders.ReminderLifecycleState
import com.routinemed.app.reminders.ReminderStateManager
import com.routinemed.app.safety.AppStartupValidator
import com.routinemed.app.safety.PermissionEducationPrompt
import com.routinemed.app.safety.PermissionEducationType
import com.routinemed.app.services.CommunicationMonitor
import com.routinemed.app.services.MedicationSyncMonitor
import com.routinemed.app.ui.navigation.AppNavigation
import com.routinemed.app.ui.theme.RoutineMedTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var userPreferences: UserPreferences
    @Inject lateinit var authService: AuthService
    @Inject lateinit var medicationRepository: MedicationRepository
    @Inject lateinit var reminderStateManager: ReminderStateManager
    @Inject lateinit var reminderScheduler: ReminderScheduler
    @Inject lateinit var appStartupValidator: AppStartupValidator
    @Inject lateinit var launchReminderRecoveryHelper: LaunchReminderRecoveryHelper
    @Inject lateinit var syncManager: SyncManager
    @Inject lateinit var communicationMonitor: CommunicationMonitor
    @Inject lateinit var medicationSyncMonitor: MedicationSyncMonitor

    private val pendingPermissionPrompts = mutableStateListOf<PermissionEducationPrompt>()

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            appStartupValidator.markPromptResolved(PermissionEducationType.NOTIFICATIONS)
        } else {
            appStartupValidator.markPromptHandled(PermissionEducationType.NOTIFICATIONS)
        }
        pendingPermissionPrompts.removeAll { it.type == PermissionEducationType.NOTIFICATIONS }
    }

    companion object {
        private const val TAG = "MainActivity"
        const val ACTION_OPEN_PATIENT_MESSAGES = "com.routinemed.app.OPEN_PATIENT_MESSAGES"
        const val EXTRA_OPEN_PATIENT_MESSAGES = "open_patient_messages"
        const val EXTRA_OPEN_CAREGIVER_ID = "open_caregiver_id"
    }

    private var pendingOpenRoute by mutableStateOf<String?>(null)
    private var pendingMessagePrompt by mutableStateOf<PendingMessagePrompt?>(null)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingOpenRoute = intent.toPendingOpenRoute()
        if (pendingOpenRoute != null) {
            lifecycleScope.launch {
                userPreferences.clearPendingCaregiverAlert()
            }
        }

        lifecycleScope.launch {
            appStartupValidator.validateAndHeal()
            authService.userId?.let {
                runCatching {
                    val token = FirebaseMessaging.getInstance().token
                    token.addOnSuccessListener { fcmToken ->
                        lifecycleScope.launch {
                            authService.saveFcmToken(it, fcmToken)
                        }
                    }
                }
                communicationMonitor.start(lifecycleScope, it)
            }
            pendingPermissionPrompts.clear()
            pendingPermissionPrompts.addAll(appStartupValidator.getPendingPermissionPrompts())
            maybeHandlePendingCommunication()
        }

        lifecycleScope.launch {
            combine(
                authService.currentUser,
                userPreferences.currentMode
            ) { firebaseUser, mode ->
                firebaseUser?.uid to mode
            }
                .distinctUntilChanged()
                .collect { (currentUserId, mode) ->
                    if (currentUserId.isNullOrBlank()) {
                        medicationSyncMonitor.stop()
                        return@collect
                    }

                    if (mode == "CAREGIVER") {
                        medicationSyncMonitor.stop()
                        val medications = medicationRepository.getAllMedicationsOnce()
                        reminderScheduler.cancelAllScheduledReminders(medications)
                        reminderStateManager.clearActiveReminder()
                        Log.i(TAG, "Caregiver mode active - local medication reminders disabled")
                    } else {
                        syncManager.triggerImmediateSync()
                        launchReminderRecoveryHelper.recoverOnLaunch()
                        medicationSyncMonitor.start(lifecycleScope, currentUserId)
                        Log.i(TAG, "Patient mode active - local medication reminders enabled")
                    }
                }
        }

        recoverActiveReminderIfNeeded()

        setContent {
            val darkMode = userPreferences.darkMode.collectAsStateWithLifecycle(false).value
            val textScale = userPreferences.textSizeScale.collectAsStateWithLifecycle(1.0f).value
            val prompts = remember { pendingPermissionPrompts }

            RoutineMedTheme(darkTheme = darkMode, textScale = textScale) {
                AppNavigation(
                    userPreferences = userPreferences,
                    pendingOpenRoute = pendingOpenRoute,
                    onPendingOpenHandled = { pendingOpenRoute = null }
                )

                pendingMessagePrompt?.let { prompt ->
                    AlertDialog(
                        onDismissRequest = { },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    lifecycleScope.launch {
                                        userPreferences.clearPendingCaregiverAlert()
                                    }
                                    pendingMessagePrompt = null
                                    pendingOpenRoute = com.routinemed.app.ui.navigation.Screen.PatientMessaging
                                        .createRoute(prompt.caregiverId)
                                }
                            ) {
                                Text("Open messages")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { pendingMessagePrompt = null }) {
                                Text("Later")
                            }
                        },
                        title = {
                            Text(
                                "You have an unread caregiver message",
                                style = MaterialTheme.typography.headlineSmall
                            )
                        },
                        text = {
                            Text(
                                "${prompt.senderName.ifBlank { "Your caregiver" }} sent: ${prompt.message}",
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    )
                }

                prompts.firstOrNull()?.let { prompt ->
                    AlertDialog(
                        onDismissRequest = { deferPermissionPrompt(prompt.type) },
                        confirmButton = {
                            TextButton(onClick = { handlePermissionPrompt(prompt) }) {
                                Text(prompt.actionLabel)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { deferPermissionPrompt(prompt.type) }) {
                                Text("Not now")
                            }
                        },
                        title = {
                            Text(
                                prompt.title,
                                style = MaterialTheme.typography.headlineSmall
                            )
                        },
                        text = {
                            Text(
                                prompt.message,
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingOpenRoute = intent.toPendingOpenRoute()
        if (pendingOpenRoute != null) {
            lifecycleScope.launch {
                userPreferences.clearPendingCaregiverAlert()
            }
        }
        lifecycleScope.launch {
            maybeHandlePendingCommunication()
        }
    }

    private fun recoverActiveReminderIfNeeded() {
        val activeReminder = reminderStateManager.getActiveReminder() ?: return
        if (activeReminder.state != ReminderLifecycleState.ACTIVE || activeReminder.isCompleted) return

        val activeDuration = System.currentTimeMillis() - activeReminder.reminderStartTime
        if (activeDuration >= ReminderForegroundService.HARD_TIMEOUT_MS) {
            Log.w(TAG, "Discarding stale ACTIVE reminder during app launch recovery")
            reminderStateManager.clearActiveReminder()
            return
        }

        Log.w(TAG, "Found ACTIVE reminder on app launch, restarting foreground service")
        val serviceIntent = ReminderForegroundService.buildRecoveryIntent(this)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
        }.onFailure { error ->
            Log.e(TAG, "Recovery service restart failed at app launch, clearing broken reminder state", error)
            reminderStateManager.clearActiveReminder()
        }
    }

    private fun handlePermissionPrompt(prompt: PermissionEducationPrompt) {
        when (prompt.type) {
            PermissionEducationType.NOTIFICATIONS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    appStartupValidator.markPromptAttempted(prompt.type)
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    appStartupValidator.markPromptResolved(prompt.type)
                    pendingPermissionPrompts.removeAll { it.type == prompt.type }
                }
            }

            PermissionEducationType.EXACT_ALARMS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    appStartupValidator.markPromptAttempted(prompt.type)
                    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                        data = Uri.parse("package:$packageName")
                    }
                    startActivity(intent)
                }
                pendingPermissionPrompts.removeAll { it.type == prompt.type }
            }

            PermissionEducationType.BATTERY_OPTIMISATION -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    appStartupValidator.markPromptAttempted(prompt.type)
                    val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
                    if (!powerManager.isIgnoringBatteryOptimizations(packageName)) {
                        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                            data = Uri.parse("package:$packageName")
                        }
                        runCatching { startActivity(intent) }
                            .recoverCatching {
                                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                            }
                    }
                }
                pendingPermissionPrompts.removeAll { it.type == prompt.type }
            }
        }
    }

    private fun deferPermissionPrompt(type: PermissionEducationType) {
        appStartupValidator.markPromptHandled(type)
        pendingPermissionPrompts.removeAll { it.type == type }
    }

    override fun onDestroy() {
        communicationMonitor.stop()
        medicationSyncMonitor.stop()
        super.onDestroy()
    }

    private suspend fun maybeHandlePendingCommunication() {
        if (intent?.getBooleanExtra(EXTRA_OPEN_PATIENT_MESSAGES, false) == true) return

        val caregiverId = userPreferences.pendingCaregiverAlertId.first()
        val senderName = userPreferences.pendingCaregiverAlertName.first()
        val message = userPreferences.pendingCaregiverAlertMessage.first()
        val isUrgent = userPreferences.pendingCaregiverAlertUrgent.first()
        if (caregiverId.isBlank() || message.isBlank()) return

        if (isUrgent) {
            userPreferences.clearPendingCaregiverAlert()
            startActivity(
                Intent(this, CaregiverAlertActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(CaregiverAlertActivity.EXTRA_CAREGIVER_ID, caregiverId)
                    putExtra(CaregiverAlertActivity.EXTRA_SENDER_NAME, senderName)
                    putExtra(CaregiverAlertActivity.EXTRA_MESSAGE, message)
                }
            )
        } else {
            pendingMessagePrompt = PendingMessagePrompt(
                caregiverId = caregiverId,
                senderName = senderName,
                message = message
            )
        }
    }

    private fun Intent?.toPendingOpenRoute(): String? {
        val shouldOpenMessages = this?.getBooleanExtra(EXTRA_OPEN_PATIENT_MESSAGES, false) == true ||
            this?.action == ACTION_OPEN_PATIENT_MESSAGES
        if (!shouldOpenMessages) return null
        val caregiverId = this?.getStringExtra(EXTRA_OPEN_CAREGIVER_ID)
            .orEmpty()
            .ifBlank { this?.getStringExtra("senderId").orEmpty() }
        return if (caregiverId.isNotBlank()) {
            com.routinemed.app.ui.navigation.Screen.PatientMessaging.createRoute(caregiverId)
        } else {
            com.routinemed.app.ui.navigation.Screen.PatientMessagesHub.route
        }
    }

    private data class PendingMessagePrompt(
        val caregiverId: String,
        val senderName: String,
        val message: String
    )
}
