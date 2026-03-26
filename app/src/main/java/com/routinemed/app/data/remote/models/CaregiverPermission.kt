package com.routinemed.app.data.remote.models

enum class CaregiverPermission(
    val label: String,
    val description: String
) {
    VIEW_ONLY(
        "View only",
        "Can see medication schedules and history."
    ),
    MANAGE_MEDICATIONS(
        "Manage medications",
        "Can add, edit, and remove medications and routines."
    ),
    FULL_SUPPORT(
        "Full support",
        "Can manage medications and receive missed-dose and escalation alerts."
    );

    val canManageMedications: Boolean
        get() = this == MANAGE_MEDICATIONS || this == FULL_SUPPORT

    val canReceiveEscalationAlerts: Boolean
        get() = this == FULL_SUPPORT

    companion object {
        fun fromStoredValue(value: String?): CaregiverPermission {
            return entries.firstOrNull { it.name == value } ?: VIEW_ONLY
        }
    }
}
