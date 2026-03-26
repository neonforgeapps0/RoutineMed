package com.routinemed.app.reminders

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lightweight SharedPreferences store that survives process death and device reboots.
 */
@Singleton
class ReminderStateManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    data class ActiveReminderState(
        val reminderId: String,
        val medicationId: Long,
        val medicationName: String,
        val dose: String,
        val routineType: String,
        val routineLabel: String,
        val reminderStartTime: Long,
        val escalationCount: Int,
        val state: ReminderLifecycleState,
        val isCompleted: Boolean
    )

    data class PendingReminderState(
        val reminderId: String,
        val medicationId: Long,
        val medicationName: String,
        val dose: String,
        val routineType: String,
        val routineLabel: String
    )

    companion object {
        private const val TAG = "ReminderStateManager"
        private const val PREFS_NAME = "reminder_state"

        private const val KEY_ACTIVE_REMINDER_ID = "active_reminder_id"
        private const val KEY_ACTIVE_MED_ID = "active_med_id"
        private const val KEY_ACTIVE_MED_NAME = "active_med_name"
        private const val KEY_ACTIVE_MED_DOSE = "active_med_dose"
        private const val KEY_ACTIVE_ROUTINE_TYPE = "active_routine_type"
        private const val KEY_ACTIVE_ROUTINE_LABEL = "active_routine_label"
        private const val KEY_REMINDER_START_TIME = "reminder_start_time"
        private const val KEY_ESCALATION_COUNT = "escalation_count"
        private const val KEY_LAST_ESCALATION_TIME = "last_escalation_time"
        private const val KEY_LAST_SERVICE_HEARTBEAT_TIME = "last_service_heartbeat_time"
        private const val KEY_STATE = "lifecycle_state"
        private const val KEY_CAREGIVER_ALERT_SENT = "caregiver_alert_sent"
        private const val KEY_IS_COMPLETED = "is_completed"
        private const val KEY_LAST_INTEGRITY_RECOVERY_AT = "last_integrity_recovery_at"
        private const val KEY_LAST_FIRED_PREFIX = "last_fired_"
        private const val KEY_PENDING_REMINDER_ID = "pending_reminder_id"
        private const val KEY_PENDING_MED_ID = "pending_med_id"
        private const val KEY_PENDING_MED_NAME = "pending_med_name"
        private const val KEY_PENDING_MED_DOSE = "pending_med_dose"
        private const val KEY_PENDING_ROUTINE_TYPE = "pending_routine_type"
        private const val KEY_PENDING_ROUTINE_LABEL = "pending_routine_label"

        const val DEDUP_WINDOW_MS = 10 * 60 * 1000L
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun currentState(): ReminderLifecycleState {
        val name = prefs.getString(KEY_STATE, ReminderLifecycleState.IDLE.name)
        return try {
            ReminderLifecycleState.valueOf(name ?: ReminderLifecycleState.IDLE.name)
        } catch (_: IllegalArgumentException) {
            ReminderLifecycleState.IDLE
        }
    }

    fun transitionTo(newState: ReminderLifecycleState) {
        val old = currentState()
        prefs.edit().putString(KEY_STATE, newState.name).apply()
        Log.d(TAG, "State transition: $old -> $newState")
    }

    fun isAlreadyActiveFor(medicationId: Long): Boolean {
        val active = getActiveReminder()
        return active?.medicationId == medicationId &&
            active.state == ReminderLifecycleState.ACTIVE &&
            !active.isCompleted
    }

    @Synchronized
    fun tryActivateReminder(
        reminderId: String,
        medicationId: Long,
        medicationName: String,
        dose: String,
        routineType: String,
        routineLabel: String
    ): Boolean {
        val current = getActiveReminder()
        if (current != null &&
            current.state == ReminderLifecycleState.ACTIVE &&
            !current.isCompleted
        ) {
            queuePendingReminder(
                reminderId = reminderId,
                medicationId = medicationId,
                medicationName = medicationName,
                dose = dose,
                routineType = routineType,
                routineLabel = routineLabel
            )
            Log.w(TAG, "Active reminder already showing, queued next reminderId=$reminderId")
            return false
        }

        setActiveReminder(
            medicationId = medicationId,
            medicationName = medicationName,
            dose = dose,
            routineType = routineType,
            routineLabel = routineLabel,
            reminderId = reminderId
        )
        return true
    }

    fun setActiveReminder(
        medicationId: Long,
        medicationName: String,
        dose: String,
        routineType: String,
        routineLabel: String,
        reminderId: String = buildReminderId(medicationId, routineType, routineLabel)
    ) {
        val now = System.currentTimeMillis()
        prefs.edit()
            .putString(KEY_ACTIVE_REMINDER_ID, reminderId)
            .putLong(KEY_ACTIVE_MED_ID, medicationId)
            .putString(KEY_ACTIVE_MED_NAME, medicationName)
            .putString(KEY_ACTIVE_MED_DOSE, dose)
            .putString(KEY_ACTIVE_ROUTINE_TYPE, routineType)
            .putString(KEY_ACTIVE_ROUTINE_LABEL, routineLabel)
            .putLong(KEY_REMINDER_START_TIME, now)
            .putInt(KEY_ESCALATION_COUNT, 0)
            .putLong(KEY_LAST_ESCALATION_TIME, now)
            .putLong(KEY_LAST_SERVICE_HEARTBEAT_TIME, now)
            .putBoolean(KEY_CAREGIVER_ALERT_SENT, false)
            .putBoolean(KEY_IS_COMPLETED, false)
            .putString(KEY_STATE, ReminderLifecycleState.ACTIVE.name)
            .apply()
        Log.d(TAG, "Active reminder saved: $medicationName (id=$medicationId)")
    }

    fun clearActiveReminder() {
        prefs.edit()
            .remove(KEY_ACTIVE_REMINDER_ID)
            .remove(KEY_ACTIVE_MED_ID)
            .remove(KEY_ACTIVE_MED_NAME)
            .remove(KEY_ACTIVE_MED_DOSE)
            .remove(KEY_ACTIVE_ROUTINE_TYPE)
            .remove(KEY_ACTIVE_ROUTINE_LABEL)
            .remove(KEY_REMINDER_START_TIME)
            .remove(KEY_ESCALATION_COUNT)
            .remove(KEY_LAST_ESCALATION_TIME)
            .remove(KEY_LAST_SERVICE_HEARTBEAT_TIME)
            .remove(KEY_CAREGIVER_ALERT_SENT)
            .remove(KEY_IS_COMPLETED)
            .remove(KEY_LAST_INTEGRITY_RECOVERY_AT)
            .putString(KEY_STATE, ReminderLifecycleState.IDLE.name)
            .apply()
        Log.d(TAG, "Active reminder cleared -> IDLE")
    }

    fun queuePendingReminder(
        reminderId: String,
        medicationId: Long,
        medicationName: String,
        dose: String,
        routineType: String,
        routineLabel: String
    ) {
        prefs.edit()
            .putString(KEY_PENDING_REMINDER_ID, reminderId)
            .putLong(KEY_PENDING_MED_ID, medicationId)
            .putString(KEY_PENDING_MED_NAME, medicationName)
            .putString(KEY_PENDING_MED_DOSE, dose)
            .putString(KEY_PENDING_ROUTINE_TYPE, routineType)
            .putString(KEY_PENDING_ROUTINE_LABEL, routineLabel)
            .apply()
    }

    fun getPendingReminder(): PendingReminderState? {
        val pendingMedicationId = prefs.getLong(KEY_PENDING_MED_ID, -1L)
        if (pendingMedicationId < 0L) return null
        return PendingReminderState(
            reminderId = prefs.getString(KEY_PENDING_REMINDER_ID, null)
                ?: buildReminderId(
                    pendingMedicationId,
                    prefs.getString(KEY_PENDING_ROUTINE_TYPE, "") ?: "",
                    prefs.getString(KEY_PENDING_ROUTINE_LABEL, "") ?: ""
                ),
            medicationId = pendingMedicationId,
            medicationName = prefs.getString(KEY_PENDING_MED_NAME, "Medication") ?: "Medication",
            dose = prefs.getString(KEY_PENDING_MED_DOSE, "") ?: "",
            routineType = prefs.getString(KEY_PENDING_ROUTINE_TYPE, "") ?: "",
            routineLabel = prefs.getString(KEY_PENDING_ROUTINE_LABEL, "") ?: ""
        )
    }

    fun consumePendingReminder(): PendingReminderState? {
        val pending = getPendingReminder() ?: return null
        prefs.edit()
            .remove(KEY_PENDING_REMINDER_ID)
            .remove(KEY_PENDING_MED_ID)
            .remove(KEY_PENDING_MED_NAME)
            .remove(KEY_PENDING_MED_DOSE)
            .remove(KEY_PENDING_ROUTINE_TYPE)
            .remove(KEY_PENDING_ROUTINE_LABEL)
            .apply()
        return pending
    }

    fun clearRestoreSensitiveState(activeMedicationIds: Set<Long>) {
        clearDedupHistory()
        prefs.edit()
            .remove(KEY_LAST_INTEGRITY_RECOVERY_AT)
            .apply()

        val active = getActiveReminder() ?: return
        if (active.medicationId !in activeMedicationIds || active.state.isTerminal || active.isCompleted) {
            clearActiveReminder()
        }
    }

    fun hasActiveReminder(): Boolean = prefs.getLong(KEY_ACTIVE_MED_ID, -1L) >= 0L

    fun getActiveReminder(): ActiveReminderState? {
        if (!hasActiveReminder()) return null
        return ActiveReminderState(
            reminderId = prefs.getString(KEY_ACTIVE_REMINDER_ID, null)
                ?: buildReminderId(getActiveMedicationId(), getActiveRoutineType(), getActiveRoutineLabel()),
            medicationId = getActiveMedicationId(),
            medicationName = getActiveMedicationName(),
            dose = getActiveMedicationDose(),
            routineType = getActiveRoutineType(),
            routineLabel = getActiveRoutineLabel(),
            reminderStartTime = getReminderStartTime(),
            escalationCount = getEscalationCount(),
            state = currentState(),
            isCompleted = prefs.getBoolean(KEY_IS_COMPLETED, false)
        )
    }

    fun getActiveMedicationId(): Long = prefs.getLong(KEY_ACTIVE_MED_ID, -1L)
    fun getActiveMedicationName(): String =
        prefs.getString(KEY_ACTIVE_MED_NAME, "Medication") ?: "Medication"
    fun getActiveMedicationDose(): String =
        prefs.getString(KEY_ACTIVE_MED_DOSE, "") ?: ""
    fun getActiveRoutineType(): String =
        prefs.getString(KEY_ACTIVE_ROUTINE_TYPE, "") ?: ""
    fun getActiveRoutineLabel(): String =
        prefs.getString(KEY_ACTIVE_ROUTINE_LABEL, "") ?: ""
    fun getReminderStartTime(): Long = prefs.getLong(KEY_REMINDER_START_TIME, 0L)

    fun getEscalationCount(): Int = prefs.getInt(KEY_ESCALATION_COUNT, 0)

    fun incrementEscalation(): Int {
        val next = prefs.getInt(KEY_ESCALATION_COUNT, 0) + 1
        prefs.edit()
            .putInt(KEY_ESCALATION_COUNT, next)
            .putLong(KEY_LAST_ESCALATION_TIME, System.currentTimeMillis())
            .apply()
        Log.d(TAG, "Escalation count incremented to $next")
        return next
    }

    fun getLastEscalationTime(): Long = prefs.getLong(KEY_LAST_ESCALATION_TIME, 0L)

    fun setLastEscalationTime(epochMs: Long) {
        prefs.edit().putLong(KEY_LAST_ESCALATION_TIME, epochMs).apply()
    }

    fun getLastServiceHeartbeatTime(): Long =
        prefs.getLong(KEY_LAST_SERVICE_HEARTBEAT_TIME, 0L)

    fun touchServiceHeartbeat(epochMs: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(KEY_LAST_SERVICE_HEARTBEAT_TIME, epochMs).apply()
    }

    fun debugOverrideActiveReminder(
        reminderStartTime: Long = getReminderStartTime(),
        escalationCount: Int = getEscalationCount(),
        lastEscalationTime: Long = getLastEscalationTime(),
        lastServiceHeartbeatTime: Long = getLastServiceHeartbeatTime(),
        state: ReminderLifecycleState = currentState(),
        isCompleted: Boolean = prefs.getBoolean(KEY_IS_COMPLETED, false),
        caregiverAlertSent: Boolean = wasCaregiverAlertSent()
    ) {
        if (!hasActiveReminder()) {
            Log.w(TAG, "debugOverrideActiveReminder ignored because no active reminder exists")
            return
        }

        prefs.edit()
            .putLong(KEY_REMINDER_START_TIME, reminderStartTime)
            .putInt(KEY_ESCALATION_COUNT, escalationCount)
            .putLong(KEY_LAST_ESCALATION_TIME, lastEscalationTime)
            .putLong(KEY_LAST_SERVICE_HEARTBEAT_TIME, lastServiceHeartbeatTime)
            .putString(KEY_STATE, state.name)
            .putBoolean(KEY_IS_COMPLETED, isCompleted)
            .putBoolean(KEY_CAREGIVER_ALERT_SENT, caregiverAlertSent)
            .apply()

        Log.d(
            TAG,
            "debugOverrideActiveReminder applied: start=$reminderStartTime escalation=$escalationCount state=$state"
        )
    }

    fun debugSummary(): String {
        val active = getActiveReminder()
        return if (active == null) {
            "No active reminder"
        } else {
            "Active ${active.medicationName} (${active.state.name}, escalation ${active.escalationCount})"
        }
    }

    fun markCompleted() {
        prefs.edit().putBoolean(KEY_IS_COMPLETED, true).apply()
        Log.d(TAG, "Reminder marked completed in state=${currentState()}")
    }

    fun canRunIntegrityRecovery(minIntervalMs: Long): Boolean {
        val lastAttempt = prefs.getLong(KEY_LAST_INTEGRITY_RECOVERY_AT, 0L)
        return System.currentTimeMillis() - lastAttempt >= minIntervalMs
    }

    fun markIntegrityRecoveryAttempt() {
        prefs.edit()
            .putLong(KEY_LAST_INTEGRITY_RECOVERY_AT, System.currentTimeMillis())
            .apply()
    }

    fun wasCaregiverAlertSent(): Boolean =
        prefs.getBoolean(KEY_CAREGIVER_ALERT_SENT, false)

    fun setCaregiverAlertSent() {
        prefs.edit().putBoolean(KEY_CAREGIVER_ALERT_SENT, true).apply()
        Log.d(TAG, "Caregiver alert sent flag set")
    }

    fun markAlarmFired(medicationId: Long) {
        prefs.edit()
            .putLong("$KEY_LAST_FIRED_PREFIX$medicationId", System.currentTimeMillis())
            .apply()
        Log.d(TAG, "Alarm-fired mark set for medicationId=$medicationId")
    }

    fun wasAlarmFiredRecently(medicationId: Long): Boolean {
        val lastFired = prefs.getLong("$KEY_LAST_FIRED_PREFIX$medicationId", 0L)
        val recent = (System.currentTimeMillis() - lastFired) < DEDUP_WINDOW_MS
        if (recent) Log.d(TAG, "Dedup: skipping backup worker for medicationId=$medicationId")
        return recent
    }

    private fun clearDedupHistory() {
        val editor = prefs.edit()
        prefs.all.keys
            .filter { it.startsWith(KEY_LAST_FIRED_PREFIX) }
            .forEach(editor::remove)
        editor.apply()
    }

    private fun buildReminderId(
        medicationId: Long,
        routineType: String,
        routineLabel: String
    ): String = "$medicationId:$routineType:$routineLabel"
}
