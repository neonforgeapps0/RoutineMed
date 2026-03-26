package com.routinemed.app.safety

import android.app.AlarmManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.work.WorkManager
import com.routinemed.app.data.remote.AuthService
import com.routinemed.app.data.remote.FirestoreService
import com.routinemed.app.reminders.ReminderForegroundService
import com.routinemed.app.reminders.ReminderStateManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class DiagnosticsSnapshot(
    val activeReminder: String,
    val syncStatus: String,
    val exactAlarmAllowed: Boolean,
    val batteryOptimisationDisabled: Boolean,
    val auditAppendOnlyExpected: Boolean,
    val reminderHardTimeoutMinutes: Int,
    val authState: String,
    val linkedPatientCount: Int,
    val linkedCaregiverCount: Int,
    val caregiverPermissionSummary: String,
    val lastRestoreSummary: String,
    val reminderSchedulerSummary: String
)

@Singleton
class AppDiagnosticsHelper @Inject constructor(
    @ApplicationContext private val context: Context,
    private val authService: AuthService,
    private val firestoreService: FirestoreService,
    private val reminderStateManager: ReminderStateManager,
    private val appDiagnosticsLogger: AppDiagnosticsLogger,
    private val restoreStateStore: RestoreStateStore
) {
    companion object {
        private const val TAG = "AppDiagnostics"
    }

    suspend fun loadSnapshot(): DiagnosticsSnapshot {
        val activeReminder = reminderStateManager.getActiveReminder()?.let {
            "${it.medicationName} (${it.state.name}, escalation ${it.escalationCount})"
        } ?: "None"

        val syncStatus = resolveSyncStatus()
        val userId = authService.userId
        val userDoc = userId?.let { firestoreService.getUser(it) }
        val restoreStatus = restoreStateStore.getLastRestoreResult()
        val schedulerHealth = restoreStateStore.getReminderSchedulerHealth()
        val caregiverPermissionSummary = if (userDoc != null && userId != null && "CAREGIVER" in userDoc.roles) {
            val mappedPermissions = userDoc.linkedPatients.map { patientId ->
                val permission = firestoreService.getCaregiverPermission(patientId, userId)?.name ?: "UNKNOWN"
                "${patientId.take(6)}=$permission"
            }
            mappedPermissions.joinToString().ifBlank { "None" }
        } else {
            userDoc?.caregiverPermissions
                ?.entries
                ?.joinToString { "${it.key.take(6)}=${it.value}" }
                .orEmpty()
                .ifBlank { "None" }
        }

        return DiagnosticsSnapshot(
            activeReminder = activeReminder,
            syncStatus = syncStatus,
            exactAlarmAllowed = isExactAlarmAllowed(),
            batteryOptimisationDisabled = isBatteryOptimisationDisabled(),
            auditAppendOnlyExpected = true,
            reminderHardTimeoutMinutes = ReminderForegroundService.HARD_TIMEOUT_MS.div(60_000L).toInt(),
            authState = userId ?: "Signed out",
            linkedPatientCount = userDoc?.linkedPatients?.size ?: 0,
            linkedCaregiverCount = userDoc?.linkedCaregivers?.size ?: 0,
            caregiverPermissionSummary = caregiverPermissionSummary,
            lastRestoreSummary = "${restoreStatus.status}: ${restoreStatus.summary}",
            reminderSchedulerSummary = "${schedulerHealth.status}: ${schedulerHealth.summary}"
        )
    }

    private fun resolveSyncStatus(): String {
        return try {
            val states = WorkManager.getInstance(context)
                .getWorkInfosForUniqueWork("routinemed_sync")
                .get()
                .map { it.state }
            if (states.isEmpty()) "No sync work scheduled" else states.joinToString()
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(TAG, "Could not load sync diagnostics", e)
            "Unavailable"
        }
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
}
