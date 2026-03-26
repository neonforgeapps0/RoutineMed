package com.routinemed.app.reminders

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.routinemed.app.data.models.LogStatus
import com.routinemed.app.data.models.RoutineType
import com.routinemed.app.data.remote.AuthService
import com.routinemed.app.data.remote.FirestoreService
import com.routinemed.app.domain.usecases.LogMedicationActionUseCase
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

@HiltWorker
class ReminderIntegrityWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val reminderStateManager: ReminderStateManager,
    private val logMedicationActionUseCase: LogMedicationActionUseCase,
    private val authService: AuthService,
    private val firestoreService: FirestoreService,
    private val reminderMissedDoseHandler: ReminderMissedDoseHandler
) : CoroutineWorker(appContext, params) {

    companion object {
        private const val TAG = "ReminderIntegrity"
        private const val UNIQUE_WORK_NAME = "routinemed_reminder_integrity"
        private const val RECOVERY_COOLDOWN_MS = 2 * 60 * 1000L
        private const val ESCALATION_GRACE_MS = 60 * 1000L
        private const val ESCALATION_INTERVAL_MS = 5 * 60 * 1000L
        private const val HEARTBEAT_STALE_MS = ESCALATION_INTERVAL_MS + ESCALATION_GRACE_MS
        private const val HARD_TIMEOUT_MS = ReminderForegroundService.HARD_TIMEOUT_MS
        private const val FAIL_SAFE_ACTIVE_WINDOW_MS =
            ((ReminderForegroundService.MAX_ESCALATIONS + 1L) * 5L * 60L * 1000L) + ESCALATION_GRACE_MS

        fun schedulePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<ReminderIntegrityWorker>(
                15, TimeUnit.MINUTES
            ).build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }

    override suspend fun doWork(): Result {
        val active = reminderStateManager.getActiveReminder()
        if (active == null) {
            Log.d(TAG, "Integrity check: no active reminder")
            return Result.success()
        }

        if (active.state.isTerminal || active.isCompleted) {
            Log.w(TAG, "Integrity check: stale terminal reminder found, clearing state")
            reminderStateManager.clearActiveReminder()
            return Result.success()
        }

        if (active.state != ReminderLifecycleState.ACTIVE) {
            Log.d(TAG, "Integrity check: state=${active.state}, no ACTIVE recovery needed")
            return Result.success()
        }

        val now = System.currentTimeMillis()
        val activeDuration = now - active.reminderStartTime
        val expectedEscalationCount = (activeDuration / ESCALATION_INTERVAL_MS).toInt()
        val lastEscalationAge = now - reminderStateManager.getLastEscalationTime()
        val lastHeartbeatAge = now - reminderStateManager.getLastServiceHeartbeatTime()

        if (activeDuration >= HARD_TIMEOUT_MS) {
            Log.w(TAG, "Hard timeout reached after ${activeDuration / 60000} minutes, forcing MISSED")
            markMissedIfNeeded(active, "integrity_hard_timeout")
            return Result.success()
        }

        if (active.escalationCount > ReminderForegroundService.MAX_ESCALATIONS ||
            activeDuration > FAIL_SAFE_ACTIVE_WINDOW_MS
        ) {
            Log.w(TAG, "Integrity check: reminder exceeded safe window, failing safe to MISSED")
            markMissedIfNeeded(active, "integrity_fail_safe_window")
            return Result.success()
        }

        val serviceHealthy = lastHeartbeatAge <= HEARTBEAT_STALE_MS
        val escalationStuck = expectedEscalationCount > active.escalationCount &&
            lastEscalationAge > (ESCALATION_INTERVAL_MS + ESCALATION_GRACE_MS)

        if (!serviceHealthy) {
            Log.w(
                TAG,
                "Integrity check: service heartbeat is stale (${lastHeartbeatAge}ms), restarting recovery"
            )
            restartReminderServiceIfAllowed()
            return Result.success()
        }

        if (escalationStuck) {
            Log.w(
                TAG,
                "Integrity check: escalation appears stuck (expected=$expectedEscalationCount actual=${active.escalationCount}), resuming"
            )
            restartReminderServiceIfAllowed()
            return Result.success()
        }

        Log.d(TAG, "Integrity check: reminder healthy for '${active.medicationName}'")
        return Result.success()
    }

    private fun restartReminderServiceIfAllowed() {
        if (!reminderStateManager.canRunIntegrityRecovery(RECOVERY_COOLDOWN_MS)) {
            Log.d(TAG, "Integrity recovery throttled to avoid restart loops")
            return
        }

        reminderStateManager.markIntegrityRecoveryAttempt()
        val recoveryIntent = ReminderForegroundService.buildRecoveryIntent(applicationContext)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                applicationContext.startForegroundService(recoveryIntent)
            } else {
                applicationContext.startService(recoveryIntent)
            }
            Log.d(TAG, "Integrity recovery: foreground service restart requested")
        } catch (e: Exception) {
            Log.e(TAG, "Integrity recovery: failed to restart foreground service", e)
        }
    }

    private suspend fun markMissedIfNeeded(
        active: ReminderStateManager.ActiveReminderState,
        source: String
    ) {
        val completed = reminderMissedDoseHandler.completeAsMissedIfNeeded(
            source = source,
            activeState = active
        )
        if (!completed) {
            Log.d(TAG, "Reminder already handled before $source could complete it")
        }
    }
}
