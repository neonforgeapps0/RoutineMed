package com.routinemed.app.ui.navigation

import android.net.Uri

sealed class Screen(val route: String) {

    // ── Auth ──────────────────────────────────────────────────────────────────
    object Login          : Screen("login")
    object Register       : Screen("register")
    object RoleSelection  : Screen("role_selection")

    // ── Bottom navigation tabs (Patient mode) ─────────────────────────────────
    object Home           : Screen("home")
    object Schedule       : Screen("schedule")
    object History        : Screen("history")
    object Settings       : Screen("settings")

    // ── Bottom navigation tabs (Caregiver mode) ───────────────────────────────
    object CaregiverDashboard : Screen("caregiver_dashboard")
    object CaregiverPatients  : Screen("caregiver_dashboard") // same as dashboard — tab alias
    object CaregiverMessages  : Screen("caregiver_messages_list")

    // ── Full-screen flows (bottom nav hidden) ─────────────────────────────────
    object AddMedication  : Screen("add_medication")

    object EditMedication : Screen("edit_medication/{medicationId}") {
        fun createRoute(medicationId: Long) = "edit_medication/$medicationId"
    }

    object DoseSuccess : Screen("dose_success/{medicationName}/{streak}") {
        fun createRoute(medicationName: String, streak: Int) =
            "dose_success/${medicationName.encode()}/$streak"
    }

    object MissedDoseAlert : Screen("missed_dose_alert/{medicationName}") {
        fun createRoute(medicationName: String) = "missed_dose_alert/${medicationName.encode()}"
    }

    object LowStockAlert : Screen("low_stock_alert/{medicationName}") {
        fun createRoute(medicationName: String) = "low_stock_alert/${medicationName.encode()}"
    }

    object RefillSetup : Screen("refill_setup/{medicationName}") {
        fun createRoute(medicationName: String) = "refill_setup/${medicationName.encode()}"
    }

    object RefillReceived : Screen("refill_received/{medicationName}") {
        fun createRoute(medicationName: String) = "refill_received/${medicationName.encode()}"
    }

    object WeeklyAdherenceReport : Screen("weekly_adherence_report")
    object CaregiverAccess : Screen("caregiver_access")
    object AuditHistory : Screen("audit_history")
    object PatientMessagesHub : Screen("patient_messages_hub")
    object PatientMessaging : Screen("patient_messaging/{caregiverId}") {
        fun createRoute(caregiverId: String) = "patient_messaging/$caregiverId"
    }

    object Reminder : Screen("reminder/{medicationId}/{routineType}") {
        fun createRoute(medicationId: Long, routineType: String) =
            "reminder/$medicationId/$routineType"
    }

    // ── Caregiver flows ───────────────────────────────────────────────────────
    object GenerateInvite  : Screen("generate_invite")
    object EnterInvite     : Screen("enter_invite")

    object PatientProfile : Screen("patient_profile/{patientId}") {
        fun createRoute(patientId: String) = "patient_profile/$patientId"
    }

    object CaregiverMessaging : Screen("caregiver_messaging/{patientId}") {
        fun createRoute(patientId: String) = "caregiver_messaging/$patientId"
    }

    object CaregiverMedicationEditor : Screen("caregiver_medication_editor/{patientId}/{medicationId}") {
        fun createRoute(patientId: String, medicationId: String = "new") =
            "caregiver_medication_editor/$patientId/$medicationId"
    }

    object SendRemoteAlert : Screen("send_remote_alert/{patientId}") {
        fun createRoute(patientId: String) = "send_remote_alert/$patientId"
    }

    object RemoteAlertSent : Screen("remote_alert_sent/{patientId}") {
        fun createRoute(patientId: String) = "remote_alert_sent/$patientId"
    }
}

private fun String.encode() = this.replace(" ", "%20").replace("/", "%2F")
fun String.decodeRouteSegment() = Uri.decode(this)

val patientBottomNavRoutes = setOf(
    Screen.Home.route,
    Screen.Schedule.route,
    Screen.History.route,
    Screen.Settings.route
)

val caregiverBottomNavRoutes = setOf(
    Screen.CaregiverDashboard.route,
    Screen.CaregiverMessages.route,
    Screen.Settings.route
)
