package com.routinemed.app.ui.screens

import android.app.TimePickerDialog
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LocalPharmacy
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.routinemed.app.data.models.Routine
import com.routinemed.app.services.IncomingCommunicationNotifier
import com.routinemed.app.ui.theme.LuminaNavy
import com.routinemed.app.ui.theme.LuminaYellow
import com.routinemed.app.ui.theme.NavyHeaderGradient
import com.routinemed.app.ui.viewmodel.SettingsViewModel

@Composable
fun SettingsScreen(
    onNavigateToCaregiverAccess: () -> Unit = {},
    onNavigateToAuditHistory: () -> Unit = {},
    onSignOut: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val textScale by viewModel.textSizeScale.collectAsStateWithLifecycle()
    val darkMode by viewModel.darkMode.collectAsStateWithLifecycle()
    val ttsEnabled by viewModel.ttsEnabled.collectAsStateWithLifecycle()
    val snoozeMinutes by viewModel.snoozeMinutes.collectAsStateWithLifecycle()
    val userRoles by viewModel.userRoles.collectAsStateWithLifecycle()
    val currentMode by viewModel.currentMode.collectAsStateWithLifecycle()
    val userDisplayName by viewModel.userDisplayName.collectAsStateWithLifecycle()
    val uiMessage by viewModel.uiMessage.collectAsStateWithLifecycle()
    val routines by viewModel.routines.collectAsStateWithLifecycle()
    val startupDiagnostics by viewModel.startupDiagnostics.collectAsStateWithLifecycle()
    val reliabilityHelp by viewModel.reliabilityHelp.collectAsStateWithLifecycle()
    val debugDiagnostics by viewModel.debugDiagnostics.collectAsStateWithLifecycle()
    val debugActionMessage by viewModel.debugActionMessage.collectAsStateWithLifecycle()
    val debugReport by viewModel.debugReport.collectAsStateWithLifecycle()
    val showDebugReportDialog by viewModel.showDebugReportDialog.collectAsStateWithLifecycle()
    val debugMenuUnlocked by viewModel.debugMenuUnlocked.collectAsStateWithLifecycle()
    val isDebugBuild = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    val notificationManager = context.getSystemService(NotificationManager::class.java)
    val canUseFullScreenAlerts = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        notificationManager?.canUseFullScreenIntent() == true
    } else {
        true
    }
    var showEditNameDialog by remember { mutableStateOf(false) }
    var pendingDisplayName by remember(userDisplayName) { mutableStateOf(userDisplayName) }

    LaunchedEffect(Unit) {
        viewModel.refreshDiagnostics()
    }

    LaunchedEffect(debugActionMessage) {
        val message = debugActionMessage ?: return@LaunchedEffect
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        viewModel.clearDebugActionMessage()
    }

    LaunchedEffect(uiMessage) {
        val message = uiMessage ?: return@LaunchedEffect
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        viewModel.clearUiMessage()
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
        ) {
            if (showDebugReportDialog && debugReport.isNotBlank()) {
                AlertDialog(
                    onDismissRequest = { viewModel.dismissDebugReportDialog() },
                    confirmButton = {
                        TextButton(onClick = { viewModel.dismissDebugReportDialog() }) {
                            Text("Close")
                        }
                    },
                    title = {
                        Text(
                            "Debug output",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    },
                    text = {
                        Column(
                            modifier = Modifier.verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                debugReport,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                )
            }

            if (showEditNameDialog) {
                AlertDialog(
                    onDismissRequest = { showEditNameDialog = false },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                viewModel.updateDisplayName(pendingDisplayName)
                                showEditNameDialog = false
                            }
                        ) {
                            Text("Save")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showEditNameDialog = false }) {
                            Text("Cancel")
                        }
                    },
                    title = {
                        Text(
                            "Your name",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    },
                    text = {
                        Column {
                            Text(
                                "This is the name your caregiver will see.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(12.dp))
                            OutlinedTextField(
                                value = pendingDisplayName,
                                onValueChange = { pendingDisplayName = it },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text("Name") }
                            )
                        }
                    }
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NavyHeaderGradient)
                    .padding(start = 24.dp, end = 24.dp, top = 52.dp, bottom = 24.dp)
            ) {
                Text(
                    "Settings",
                    style = MaterialTheme.typography.headlineLarge.copy(color = LuminaYellow, fontWeight = FontWeight.Bold),
                    modifier = if (isDebugBuild) {
                        Modifier.clickable { viewModel.onSettingsTitleTapped() }
                    } else {
                        Modifier
                    }
                )
                Text(
                    "Personalise your experience",
                    style = MaterialTheme.typography.bodyLarge.copy(color = Color.White.copy(alpha = 0.75f))
                )
            }

            Spacer(Modifier.height(20.dp))

            SectionTitle("Profile", modifier = Modifier.padding(horizontal = 24.dp))
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Person, null, modifier = Modifier.size(28.dp), tint = LuminaNavy)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Your name",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        userDisplayName.ifBlank { "Set the name you want carers to see" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = {
                        pendingDisplayName = userDisplayName
                        showEditNameDialog = true
                    }
                ) {
                    Text(
                        if (userDisplayName.isBlank()) "Add" else "Edit",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = LuminaNavy,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }

            Spacer(Modifier.height(32.dp))

            SectionTitle("Account Access", modifier = Modifier.padding(horizontal = 24.dp))
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(20.dp)
            ) {
                Text(
                    "You can use RoutineMed as a patient, a caregiver, or both.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                SettingToggleCard(
                    icon = Icons.Default.LocalPharmacy,
                    label = "Patient access",
                    description = "Manage your own medications and reminders",
                    checked = "PATIENT" in userRoles,
                    onCheckedChange = { enabled ->
                        viewModel.updateRoles(
                            patientEnabled = enabled,
                            caregiverEnabled = "CAREGIVER" in userRoles
                        )
                    }
                )
                Spacer(Modifier.height(8.dp))
                SettingToggleCard(
                    icon = Icons.Default.Group,
                    label = "Caregiver access",
                    description = "Enter a patient code and support someone else",
                    checked = "CAREGIVER" in userRoles,
                    onCheckedChange = { enabled ->
                        viewModel.updateRoles(
                            patientEnabled = "PATIENT" in userRoles,
                            caregiverEnabled = enabled
                        )
                    }
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    if ("CAREGIVER" in userRoles) {
                        "Caregiver access is ready. Switch to caregiver mode below when you want to add a patient code."
                    } else {
                        "Turn on caregiver access here any time if you need to help another person."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(32.dp))

            if (userRoles.size > 1 || "CAREGIVER" in userRoles) {
                SectionTitle("App Mode", modifier = Modifier.padding(horizontal = 24.dp))
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(20.dp)
                ) {
                    Text(
                        if (currentMode == "CAREGIVER") "You are in caregiver view"
                        else "You are in patient view",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (currentMode == "CAREGIVER") {
                            "Use this view to add a patient code and check on someone you support."
                        } else {
                            "Use this view to manage your own medicines and reminders."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { viewModel.setCurrentMode("PATIENT") },
                            enabled = "PATIENT" in userRoles && currentMode != "PATIENT",
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (currentMode == "PATIENT") LuminaNavy else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (currentMode == "PATIENT") LuminaYellow else MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            Text(
                                "Patient",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { viewModel.setCurrentMode("CAREGIVER") },
                            enabled = "CAREGIVER" in userRoles && currentMode != "CAREGIVER",
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (currentMode == "CAREGIVER") LuminaNavy else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (currentMode == "CAREGIVER") LuminaYellow else MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            Text(
                                "Caregiver",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                    if ("CAREGIVER" in userRoles) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            if (currentMode == "CAREGIVER") {
                                "Tap Dashboard at the bottom, then choose Add patient to enter a 6-digit code."
                            } else {
                                "Switch to caregiver view when you want to enter a patient code."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(32.dp))
            }

            SectionTitle("Display", modifier = Modifier.padding(horizontal = 24.dp))
            Spacer(Modifier.height(8.dp))

            SettingToggleCard(
                icon = Icons.Default.TextFields,
                label = "Large Text Size",
                description = "Bigger text for easier reading",
                checked = textScale >= 1.25f,
                onCheckedChange = { viewModel.setTextSizeScale(if (it) 1.25f else 1.0f) }
            )
            Spacer(Modifier.height(8.dp))
            SettingToggleCard(
                icon = Icons.Default.NightsStay,
                label = "Dark Mode",
                description = "Easier on the eyes at night",
                checked = darkMode,
                onCheckedChange = { viewModel.setDarkMode(it) }
            )

            Spacer(Modifier.height(32.dp))

            SectionTitle("Reminders", modifier = Modifier.padding(horizontal = 24.dp))
            Spacer(Modifier.height(8.dp))

            SettingToggleCard(
                icon = Icons.Default.MusicNote,
                label = "Sound Alerts",
                description = "Speak medication name aloud",
                checked = ttsEnabled,
                onCheckedChange = { viewModel.setTtsEnabled(it) }
            )
            Spacer(Modifier.height(8.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(20.dp)
            ) {
                Text("Snooze Duration", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Text(
                    "$snoozeMinutes minutes",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(5, 10, 15, 20, 30).forEach { mins ->
                        val selected = snoozeMinutes == mins
                        TextButton(
                            onClick = { viewModel.setSnoozeMinutes(mins) },
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) LuminaNavy else Color.Transparent)
                        ) {
                            Text(
                                "$mins",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) LuminaYellow else MaterialTheme.colorScheme.onSurface
                                )
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(32.dp))

            SectionTitle("Important Permissions", modifier = Modifier.padding(horizontal = 24.dp))
            Spacer(Modifier.height(4.dp))
            Text(
                "These settings help reminders arrive on time.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
            Spacer(Modifier.height(12.dp))

            if (reliabilityHelp.show) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(20.dp)
                ) {
                    Text(
                        reliabilityHelp.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        reliabilityHelp.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Your phone will still ask you to confirm the change.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (reliabilityHelp.checklist.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "When that screen opens, look for:",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(Modifier.height(6.dp))
                        reliabilityHelp.checklist.forEach { item ->
                            Text(
                                "• $item",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { viewModel.openReliabilityHelp() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LuminaNavy,
                            contentColor = LuminaYellow
                        )
                    ) {
                        Text(
                            reliabilityHelp.actionLabel,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            PermissionInfoCard(
                title = "Reminder notifications",
                description = if (startupDiagnostics.notificationPermissionGranted) {
                    "Notifications are already allowed."
                } else {
                    "Notifications tell you when it is time to take your medicine."
                },
                actionLabel = if (startupDiagnostics.notificationPermissionGranted) "Allowed" else "Open settings",
                enabled = !startupDiagnostics.notificationPermissionGranted,
                onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        }
                    )
                }
            )
            Spacer(Modifier.height(8.dp))
            PermissionInfoCard(
                title = "Precise reminder times",
                description = if (startupDiagnostics.exactAlarmAllowed) {
                    "Exact alarms are already allowed."
                } else {
                    "Exact alarms help RoutineMed ring at the right time."
                },
                actionLabel = if (startupDiagnostics.exactAlarmAllowed) "Allowed" else "Open settings",
                enabled = !startupDiagnostics.exactAlarmAllowed,
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        context.startActivity(
                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                        )
                    }
                }
            )
            Spacer(Modifier.height(8.dp))
            PermissionInfoCard(
                title = "Background reliability",
                description = if (startupDiagnostics.batteryOptimisationDisabled) {
                    "Battery optimisation is already turned off for RoutineMed."
                } else {
                    "Battery saving can delay medicine reminders in the background."
                },
                actionLabel = if (startupDiagnostics.batteryOptimisationDisabled) "Ready" else "Open settings",
                enabled = !startupDiagnostics.batteryOptimisationDisabled,
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        val powerManager = context.getSystemService(PowerManager::class.java)
                        if (powerManager?.isIgnoringBatteryOptimizations(context.packageName) == false) {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                )
                            }.recoverCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                )
                            }
                        }
                    }
                }
            )
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(20.dp)
            ) {
                Text(
                    "Keep RoutineMed in recent apps",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "For the best reminder alerts, go back to the Home screen instead of swiping RoutineMed away.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Some phones pause reminders when the app is fully closed from recent apps.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(32.dp))

            SectionTitle("Routine Times", modifier = Modifier.padding(horizontal = 24.dp))
            Spacer(Modifier.height(4.dp))
            Text(
                "Adjust when each routine reminder fires.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
            Spacer(Modifier.height(12.dp))

            routines.forEach { routine ->
                RoutineTimeCard(
                    routine = routine,
                    onTimeChange = { h, m -> viewModel.updateRoutineTime(routine.type, h, m) }
                )
                Spacer(Modifier.height(6.dp))
            }

            Spacer(Modifier.height(32.dp))

            if (isDebugBuild && debugMenuUnlocked) {
                SectionTitle("Debug", modifier = Modifier.padding(horizontal = 24.dp))
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(20.dp)
                ) {
                    Text(
                        "Diagnostics",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Spacer(Modifier.height(10.dp))
                    DebugLine("Active reminder", debugDiagnostics.activeReminder)
                    DebugLine("Sync work", debugDiagnostics.syncStatus)
                    DebugLine("Exact alarms", if (debugDiagnostics.exactAlarmAllowed) "Allowed" else "Needs attention")
                    DebugLine("Battery", if (debugDiagnostics.batteryOptimisationDisabled) "Optimised for reliability" else "Battery saving may interfere")
                    DebugLine("Audit history", if (debugDiagnostics.auditAppendOnlyExpected) "Append-only expected" else "Needs review")
                    DebugLine("Hard timeout", "${debugDiagnostics.reminderHardTimeoutMinutes} minutes")
                    DebugLine("Auth", debugDiagnostics.authState)
                    DebugLine("Linked patients", debugDiagnostics.linkedPatientCount.toString())
                    DebugLine("Linked caregivers", debugDiagnostics.linkedCaregiverCount.toString())
                    DebugLine("Caregiver permissions", debugDiagnostics.caregiverPermissionSummary)
                    DebugLine("Last restore", debugDiagnostics.lastRestoreSummary)
                    DebugLine("Scheduler", debugDiagnostics.reminderSchedulerSummary)
                    DebugLine("Session check", if (startupDiagnostics.authSessionConsistent) "Healthy" else "Mismatch detected")
                    DebugLine("Integrity worker", if (startupDiagnostics.integrityWorkerHealthy) "Registered" else "Needs re-register")
                    DebugLine("Permission mappings", if (startupDiagnostics.caregiverPermissionMappingHealthy) "Healthy" else "Needs attention")
                }
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(20.dp)
                ) {
                    Text(
                        "Run the reminder self-healing worker immediately.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            val queued = viewModel.runIntegrityCheckNow()
                            viewModel.refreshDiagnostics()
                            Toast.makeText(
                                context,
                                if (queued) "Integrity check queued" else "Failed to queue integrity check",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LuminaNavy,
                            contentColor = LuminaYellow
                        )
                    ) {
                        Text(
                            "RUN INTEGRITY CHECK",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(20.dp)
                ) {
                    Text(
                        "Controlled testing",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "These tools make real-device checks easier without changing release behaviour.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    DebugActionButton(
                        label = "Force Test Reminder Now",
                        onClick = { viewModel.forceTestReminderNow() }
                    )
                    Spacer(Modifier.height(8.dp))
                    DebugActionButton(
                        label = "Force Stale Active Reminder",
                        onClick = { viewModel.forceStaleActiveReminder() }
                    )
                    Spacer(Modifier.height(8.dp))
                    DebugActionButton(
                        label = "Force 90-Minute Timeout",
                        onClick = { viewModel.forceHardTimeoutScenario() }
                    )
                    Spacer(Modifier.height(8.dp))
                    DebugActionButton(
                        label = "Force Sync Now",
                        onClick = { viewModel.forceSyncNow() }
                    )
                    Spacer(Modifier.height(8.dp))
                    DebugActionButton(
                        label = "Dump Reminder State",
                        onClick = { viewModel.dumpCurrentReminderState() }
                    )
                    Spacer(Modifier.height(8.dp))
                    DebugActionButton(
                        label = "Dump Saved Schedules",
                        onClick = { viewModel.dumpSavedMedicationSchedules() }
                    )
                    Spacer(Modifier.height(8.dp))
                    DebugActionButton(
                        label = "Dump Local Medications",
                        onClick = { viewModel.dumpLocalMedications() }
                    )
                    Spacer(Modifier.height(8.dp))
                    DebugActionButton(
                        label = "Clean Remote Ghost Meds",
                        onClick = { viewModel.forceReconcileRemoteMedications() }
                    )
                    Spacer(Modifier.height(8.dp))
                    DebugActionButton(
                        label = "Dump Caregiver Permissions",
                        onClick = { viewModel.dumpCaregiverPermissionSummary() }
                    )
                    Spacer(Modifier.height(8.dp))
                    DebugActionButton(
                        label = "Dump Link State",
                        onClick = { viewModel.dumpCurrentLinkState() }
                    )
                    Spacer(Modifier.height(8.dp))
                    DebugActionButton(
                        label = "Debug Generate Invite",
                        onClick = { viewModel.debugGenerateInviteCode() }
                    )
                    Spacer(Modifier.height(8.dp))
                    DebugActionButton(
                        label = "Dump Remote Medications",
                        onClick = { viewModel.dumpRemoteMedications() }
                    )
                    Spacer(Modifier.height(8.dp))
                    DebugActionButton(
                        label = "Dump Last Restore Result",
                        onClick = { viewModel.dumpLastRestoreResult() }
                    )
                    if (debugReport.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Latest debug output",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            debugReport,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(32.dp))
            }

            if (isDebugBuild && debugMenuUnlocked) {
                TextButton(
                    onClick = { viewModel.hideDebugMenu() },
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) {
                    Text(
                        "Hide developer tools",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = LuminaNavy,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
                Spacer(Modifier.height(16.dp))
            }

            SectionTitle("Caregiver Alerts", modifier = Modifier.padding(horizontal = 24.dp))
            Spacer(Modifier.height(8.dp))
            PermissionInfoCard(
                title = "Pop urgent alerts on screen",
                description = if (canUseFullScreenAlerts) {
                    "RoutineMed is allowed to show urgent caregiver alerts on screen when your phone supports it."
                } else {
                    "Turn this on so urgent caregiver alerts can pop up on screen instead of looking like a small message."
                },
                actionLabel = if (canUseFullScreenAlerts) "Review" else "Turn On",
                enabled = true,
                onClick = {
                    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                    } else {
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        }
                    }
                    runCatching { context.startActivity(intent) }
                }
            )
            Spacer(Modifier.height(8.dp))
            PermissionInfoCard(
                title = "Caregiver alert style",
                description = "Open the Caregiver Alerts notification category and allow pop on screen, sound, and vibration.",
                actionLabel = "Open",
                enabled = true,
                onClick = {
                    val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        putExtra(Settings.EXTRA_CHANNEL_ID, IncomingCommunicationNotifier.ALERT_CHANNEL_ID)
                    }
                    runCatching { context.startActivity(intent) }
                        .recoverCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                }
                            )
                        }
                }
            )

            Spacer(Modifier.height(32.dp))

            SectionTitle("Support", modifier = Modifier.padding(horizontal = 24.dp))
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Group, null, modifier = Modifier.size(28.dp), tint = LuminaNavy)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Caregiver support", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Text("Invite a caregiver or manage their access", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = onNavigateToCaregiverAccess) {
                    Text("Open", style = MaterialTheme.typography.labelLarge.copy(color = LuminaNavy, fontWeight = FontWeight.Bold))
                }
            }

            Spacer(Modifier.height(32.dp))

            SectionTitle("Activity History", modifier = Modifier.padding(horizontal = 24.dp))
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.BarChart, null, modifier = Modifier.size(28.dp), tint = LuminaNavy)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("See Recent Changes", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Text("View a simple record of important actions", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = onNavigateToAuditHistory) {
                    Text("View", style = MaterialTheme.typography.labelLarge.copy(color = LuminaNavy, fontWeight = FontWeight.Bold))
                }
            }

            Spacer(Modifier.height(32.dp))

            SectionTitle("Account", modifier = Modifier.padding(horizontal = 24.dp))
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onSignOut,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(56.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                )
            ) {
                Icon(Icons.AutoMirrored.Filled.ExitToApp, null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Sign Out", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            }

            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun SectionTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        title,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = LuminaNavy),
        modifier = modifier
    )
}

@Composable
private fun DebugActionButton(
    label: String,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        )
    ) {
        Text(
            label,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
        )
    }
}

@Composable
private fun PermissionInfoCard(
    title: String,
    description: String,
    actionLabel: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(onClick = onClick, enabled = enabled) {
            Text(actionLabel, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
        }
    }
}

@Composable
private fun DebugLine(label: String, value: String) {
    Text(
        "$label: $value",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun SettingToggleCard(
    icon: ImageVector,
    label: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, modifier = Modifier.size(28.dp), tint = LuminaNavy)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = LuminaNavy,
                checkedTrackColor = LuminaYellow,
                uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        )
    }
}

@Composable
private fun RoutineTimeCard(routine: Routine, onTimeChange: (Int, Int) -> Unit) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                routine.type.displayName,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                "%02d:%02d".format(routine.hour, routine.minute),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(
            onClick = {
                TimePickerDialog(
                    context,
                    { _, hour, minute -> onTimeChange(hour, minute) },
                    routine.hour,
                    routine.minute,
                    true
                ).show()
            }
        ) {
            Text(
                "Set Time",
                style = MaterialTheme.typography.labelLarge.copy(
                    color = LuminaNavy,
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }
}
