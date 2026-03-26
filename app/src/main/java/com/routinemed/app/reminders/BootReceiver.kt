package com.routinemed.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.routinemed.app.data.preferences.UserPreferences
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

/**
 * Fires on BOOT_COMPLETED, QUICKBOOT_POWERON, and MY_PACKAGE_REPLACED.
 *
 * Two-stage recovery:
 *  1. Enqueue BootRescheduleWorker — reschedules all daily AlarmManager alarms
 *     and their WorkManager backups (runs a few seconds after boot, off main thread).
 *  2. Resume active reminder — if the device was rebooted while a reminder was
 *     being shown (user hadn't taken/snoozed/skipped it yet), restart the
 *     foreground service immediately so the alert resumes.
 */
@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {

    @Inject lateinit var reminderStateManager: ReminderStateManager
    @Inject lateinit var userPreferences: UserPreferences

    companion object {
        private const val TAG = "BootReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != "android.intent.action.QUICKBOOT_POWERON" &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return

        Log.d(TAG, "Boot/replace completed — rescheduling all medication alarms")

        val currentMode = runBlocking { userPreferences.currentMode.first() }
        if (currentMode == "CAREGIVER") {
            Log.d(TAG, "Boot recovery skipped because app is in caregiver mode")
            return
        }

        // 1. Reschedule all daily alarms via WorkManager (runs off the main thread)
        val rescheduleWork = OneTimeWorkRequestBuilder<BootRescheduleWorker>().build()
        WorkManager.getInstance(context).enqueue(rescheduleWork)

        // 2. Resume any reminder that was ACTIVE before the reboot.
        //    SNOOZED reminders are left alone — their reschedule alarm will fire at the
        //    correct time. Only ACTIVE reminders need the service restarted immediately.
        if (reminderStateManager.hasActiveReminder() &&
            reminderStateManager.currentState() == ReminderLifecycleState.ACTIVE
        ) {
            Log.d(TAG, "ACTIVE reminder found after boot — resuming foreground service")
            // Use the RECOVER action so the service reads state from ReminderStateManager
            // and preserves the escalation count rather than starting fresh.
            val serviceIntent = ReminderForegroundService.buildRecoveryIntent(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent)
            } else {
                context.startService(serviceIntent)
            }
        }
    }
}
