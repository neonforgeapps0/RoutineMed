package com.routinemed.app.reminders

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.routinemed.app.data.preferences.UserPreferences
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

/**
 * Runs once after device reboot to restore all medication alarms.
 */
@HiltWorker
class BootRescheduleWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val reminderScheduler: ReminderScheduler,
    private val userPreferences: UserPreferences
) : CoroutineWorker(context, params) {

    companion object {
        private const val TAG = "BootRescheduleWorker"
    }

    override suspend fun doWork(): Result {
        return try {
            if (userPreferences.currentMode.first() == "CAREGIVER") {
                Log.d(TAG, "Skipping boot reschedule because app is in caregiver mode")
                return Result.success()
            }
            reminderScheduler.rescheduleAll()
            Log.d(TAG, "All alarms rescheduled after boot")
            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to reschedule alarms after boot", e)
            Result.retry()
        }
    }
}
