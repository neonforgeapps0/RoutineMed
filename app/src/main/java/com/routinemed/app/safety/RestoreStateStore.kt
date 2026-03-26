package com.routinemed.app.safety

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class RestoreStatusSnapshot(
    val status: String,
    val summary: String,
    val timestamp: Long
)

@Singleton
class RestoreStateStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val PREFS_NAME = "restore_state_store"
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun setLastRestoreResult(status: String, summary: String) {
        prefs.edit()
            .putString("restore_status", status)
            .putString("restore_summary", summary)
            .putLong("restore_timestamp", System.currentTimeMillis())
            .apply()
    }

    fun getLastRestoreResult(): RestoreStatusSnapshot {
        return RestoreStatusSnapshot(
            status = prefs.getString("restore_status", "NONE") ?: "NONE",
            summary = prefs.getString("restore_summary", "No restore recorded yet.") ?: "No restore recorded yet.",
            timestamp = prefs.getLong("restore_timestamp", 0L)
        )
    }

    fun setReminderSchedulerHealth(summary: ReminderSchedulerHealthSummary) {
        prefs.edit()
            .putString("scheduler_status", summary.status)
            .putString("scheduler_summary", summary.summary)
            .putInt("scheduler_active_med_count", summary.activeMedicationCount)
            .putString("scheduler_active_reminder_state", summary.activeReminderState)
            .putLong("scheduler_timestamp", summary.timestamp)
            .apply()
    }

    fun getReminderSchedulerHealth(): ReminderSchedulerHealthSummary {
        return ReminderSchedulerHealthSummary(
            status = prefs.getString("scheduler_status", "UNKNOWN") ?: "UNKNOWN",
            summary = prefs.getString("scheduler_summary", "No scheduler summary recorded yet.") ?: "No scheduler summary recorded yet.",
            activeMedicationCount = prefs.getInt("scheduler_active_med_count", 0),
            activeReminderState = prefs.getString("scheduler_active_reminder_state", "UNKNOWN") ?: "UNKNOWN",
            timestamp = prefs.getLong("scheduler_timestamp", 0L)
        )
    }
}
