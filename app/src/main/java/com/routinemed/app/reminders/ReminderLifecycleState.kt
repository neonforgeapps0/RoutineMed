package com.routinemed.app.reminders

/**
 * Terminal state machine for a single reminder instance.
 *
 * IDLE           → no alarm is active for this medication/routine slot
 * ACTIVE         → alarm has fired; foreground service is running
 * SNOOZED        → user pressed Snooze; service stopped, next alarm is set
 * COMPLETED_TAKEN   → user pressed Taken (dose logged as TAKEN)
 * COMPLETED_SKIPPED → user pressed Skip  (dose logged as SKIPPED)
 * COMPLETED_MISSED  → escalation limit reached with no user action (dose logged as MISSED)
 *
 * Valid transitions:
 *   IDLE          → ACTIVE
 *   ACTIVE        → SNOOZED | COMPLETED_TAKEN | COMPLETED_SKIPPED | COMPLETED_MISSED
 *   SNOOZED       → ACTIVE (alarm re-fires after snooze delay)
 *   COMPLETED_*   → IDLE   (next day / next routine slot)
 */
enum class ReminderLifecycleState {
    IDLE,
    ACTIVE,
    SNOOZED,
    COMPLETED_TAKEN,
    COMPLETED_SKIPPED,
    COMPLETED_MISSED;

    /** True for the three states that represent a finished (non-recoverable) reminder. */
    val isTerminal: Boolean
        get() = this == COMPLETED_TAKEN ||
                this == COMPLETED_SKIPPED ||
                this == COMPLETED_MISSED
}
