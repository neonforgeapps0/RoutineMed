package com.routinemed.app.safety

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import androidx.work.WorkManager
import com.google.firebase.auth.FirebaseAuth
import com.routinemed.app.data.preferences.UserPreferences
import com.routinemed.app.data.remote.FirestoreService
import com.routinemed.app.data.remote.models.CaregiverPermission
import com.routinemed.app.reminders.NotificationHelper
import com.routinemed.app.reminders.ReminderIntegrityWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

enum class PermissionEducationType {
    NOTIFICATIONS,
    EXACT_ALARMS,
    BATTERY_OPTIMISATION
}

data class PermissionEducationPrompt(
    val type: PermissionEducationType,
    val title: String,
    val message: String,
    val actionLabel: String
)

data class StartupDiagnostics(
    val notificationPermissionGranted: Boolean,
    val exactAlarmAllowed: Boolean,
    val batteryOptimisationDisabled: Boolean,
    val authSessionConsistent: Boolean,
    val integrityWorkerHealthy: Boolean,
    val caregiverPermissionMappingHealthy: Boolean,
    val lastRestoreStatus: String,
    val reminderSchedulerStatus: String
)

@Singleton
class AppStartupValidator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val userPreferences: UserPreferences,
    private val appDiagnosticsLogger: AppDiagnosticsLogger,
    private val permissionRetryCoordinator: PermissionRetryCoordinator,
    private val firestoreService: FirestoreService,
    private val restoreStateStore: RestoreStateStore
) {
    companion object {
        private const val TAG = "StartupValidator"
    }

    suspend fun validateAndHeal() {
        val diagnostics = collectDiagnostics()

        if (!notificationChannelsExist()) {
            appDiagnosticsLogger.logWarning(TAG, "Notification channels were missing at startup")
        }

        if (!diagnostics.authSessionConsistent) {
            appDiagnosticsLogger.logWarning(TAG, "Auth/session mismatch detected at startup")
        }

        val firebaseUserId = FirebaseAuth.getInstance().currentUser?.uid
        if (!firebaseUserId.isNullOrBlank()) {
            val backendRoles = firestoreService.getUser(firebaseUserId)?.roles.orEmpty().toSet()
            val storedRoles = userPreferences.userRoles.first()
            val resolvedRoles = backendRoles.ifEmpty { storedRoles.ifEmpty { setOf("PATIENT") } }
            if (storedRoles != resolvedRoles) {
                userPreferences.setUserRoles(resolvedRoles)
                val currentMode = userPreferences.currentMode.first()
                val nextMode = when {
                    currentMode == "CAREGIVER" && "CAREGIVER" in resolvedRoles -> "CAREGIVER"
                    currentMode == "PATIENT" && "PATIENT" in resolvedRoles -> "PATIENT"
                    "PATIENT" in resolvedRoles -> "PATIENT"
                    else -> "PATIENT"
                }
                userPreferences.setCurrentMode(nextMode)
                appDiagnosticsLogger.logInfo(
                    TAG,
                    "Updated local role state from backend account roles",
                    mapOf(
                        "userId" to firebaseUserId,
                        "roles" to resolvedRoles.joinToString(),
                        "mode" to nextMode
                    )
                )
            }
        }

        if (!diagnostics.integrityWorkerHealthy) {
            appDiagnosticsLogger.logWarning(TAG, "Integrity worker registration missing, rescheduling")
            ReminderIntegrityWorker.schedulePeriodic(context)
        }

        if (!diagnostics.caregiverPermissionMappingHealthy) {
            appDiagnosticsLogger.logWarning(TAG, "Caregiver permission mappings look missing or invalid")
        }

        if (diagnostics.lastRestoreStatus == "Failure" || diagnostics.reminderSchedulerStatus == "FAILED") {
            appDiagnosticsLogger.logWarning(
                TAG,
                "Last restore or reminder rebuild reported a problem",
                mapOf(
                    "lastRestoreStatus" to diagnostics.lastRestoreStatus,
                    "reminderSchedulerStatus" to diagnostics.reminderSchedulerStatus
                )
            )
        }
    }

    suspend fun collectDiagnostics(): StartupDiagnostics = withContext(Dispatchers.IO) {
        val firebaseUserId = FirebaseAuth.getInstance().currentUser?.uid
        val storedUserId = userPreferences.userId.first()
        val currentUserDoc = firebaseUserId?.let { firestoreService.getUser(it) }
        val caregiverPermissionMappingHealthy = currentUserDoc?.let { user ->
            val patientSideHealthy = user.linkedCaregivers.all { caregiverId ->
                val stored = user.caregiverPermissions[caregiverId]
                stored != null && CaregiverPermission.entries.any { it.name == stored }
            }
            val caregiverSideHealthy = if ("CAREGIVER" in user.roles && firebaseUserId != null) {
                user.linkedPatients.all { patientId ->
                    firestoreService.getCaregiverPermission(patientId, firebaseUserId) != null
                }
            } else {
                true
            }
            patientSideHealthy && caregiverSideHealthy
        } ?: true
        val lastRestore = restoreStateStore.getLastRestoreResult()
        val schedulerHealth = restoreStateStore.getReminderSchedulerHealth()

        StartupDiagnostics(
            notificationPermissionGranted = isNotificationPermissionGranted(),
            exactAlarmAllowed = isExactAlarmAllowed(),
            batteryOptimisationDisabled = isBatteryOptimisationDisabled(),
            authSessionConsistent = firebaseUserId.isNullOrBlank() == storedUserId.isBlank() &&
                (firebaseUserId == null || firebaseUserId == storedUserId),
            integrityWorkerHealthy = hasIntegrityWorkerRegistration(),
            caregiverPermissionMappingHealthy = caregiverPermissionMappingHealthy,
            lastRestoreStatus = lastRestore.status,
            reminderSchedulerStatus = schedulerHealth.status
        )
    }

    suspend fun getPendingPermissionPrompts(): List<PermissionEducationPrompt> {
        val prompts = mutableListOf<PermissionEducationPrompt>()

        if (permissionRetryCoordinator.shouldPrompt(PermissionEducationType.NOTIFICATIONS, isNotificationPermissionGranted())) {
            prompts += PermissionEducationPrompt(
                type = PermissionEducationType.NOTIFICATIONS,
                title = "Allow reminder notifications",
                message = "RoutineMed uses notifications to tell you when it is time to take your medicine.",
                actionLabel = "Allow notifications"
            )
            permissionRetryCoordinator.markPromptShown(PermissionEducationType.NOTIFICATIONS)
        }

        if (permissionRetryCoordinator.shouldPrompt(PermissionEducationType.EXACT_ALARMS, isExactAlarmAllowed())) {
            prompts += PermissionEducationPrompt(
                type = PermissionEducationType.EXACT_ALARMS,
                title = "Allow precise reminder times",
                message = "Exact alarms help your medicine reminders ring at the right time, even when your phone is busy.",
                actionLabel = "Open alarm settings"
            )
            permissionRetryCoordinator.markPromptShown(PermissionEducationType.EXACT_ALARMS)
        }

        if (permissionRetryCoordinator.shouldPrompt(PermissionEducationType.BATTERY_OPTIMISATION, isBatteryOptimisationDisabled())) {
            prompts += PermissionEducationPrompt(
                type = PermissionEducationType.BATTERY_OPTIMISATION,
                title = "Keep reminders working in the background",
                message = "Battery saving can delay important reminders. Turning it off for RoutineMed helps reminders stay reliable.",
                actionLabel = "Open battery settings"
            )
            permissionRetryCoordinator.markPromptShown(PermissionEducationType.BATTERY_OPTIMISATION)
        }

        return prompts
    }

    fun markPromptHandled(type: PermissionEducationType) {
        permissionRetryCoordinator.markDeferred(type)
    }

    fun markPromptAttempted(type: PermissionEducationType) {
        permissionRetryCoordinator.markAttempted(type)
    }

    fun markPromptResolved(type: PermissionEducationType) {
        permissionRetryCoordinator.markResolved(type)
    }

    private fun notificationChannelsExist(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return manager.getNotificationChannel(NotificationHelper.CHANNEL_ID_REMINDERS) != null &&
            manager.getNotificationChannel(NotificationHelper.CHANNEL_ID_ONGOING) != null
    }

    private fun isNotificationPermissionGranted(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun isExactAlarmAllowed(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return alarmManager.canScheduleExactAlarms()
    }

    private fun isBatteryOptimisationDisabled(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    private fun hasIntegrityWorkerRegistration(): Boolean {
        return try {
            WorkManager.getInstance(context)
                .getWorkInfosForUniqueWork("routinemed_reminder_integrity")
                .get()
                .isNotEmpty()
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(TAG, "Could not inspect integrity worker registration", e)
            false
        }
    }
}
