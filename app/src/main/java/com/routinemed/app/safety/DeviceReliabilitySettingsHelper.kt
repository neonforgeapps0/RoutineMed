package com.routinemed.app.safety

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class ReliabilityHelpUiState(
    val show: Boolean = false,
    val title: String = "",
    val description: String = "",
    val actionLabel: String = "Open settings",
    val checklist: List<String> = emptyList()
)

@Singleton
class DeviceReliabilitySettingsHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val manufacturer = Build.MANUFACTURER.orEmpty().trim().lowercase()

    fun buildUiState(diagnostics: StartupDiagnostics): ReliabilityHelpUiState {
        val needsCorePermissionFix = !diagnostics.notificationPermissionGranted ||
            !diagnostics.exactAlarmAllowed ||
            !diagnostics.batteryOptimisationDisabled
        val needsVendorGuidance = isAggressiveBackgroundDevice()

        if (!needsCorePermissionFix && !needsVendorGuidance) {
            return ReliabilityHelpUiState(show = false)
        }

        val description = when {
            !diagnostics.notificationPermissionGranted ->
                "Tap once to open the notification setting RoutineMed needs for medicine reminders."

            !diagnostics.exactAlarmAllowed ->
                "Tap once to open the precise reminder setting so alarms can ring at the right time."

            !diagnostics.batteryOptimisationDisabled ->
                "Tap once to open the battery setting that helps reminders keep working in the background."

            isHuaweiFamilyDevice() ->
                "This phone may still hold reminders back in the background. Tap once to open the app launch or battery screen and allow RoutineMed to run in the background."

            else ->
                "This phone may limit reminders in the background. Tap once to open the most helpful setting for keeping reminders reliable."
        }

        return ReliabilityHelpUiState(
            show = true,
            title = "Reminder reliability help",
            description = description,
            actionLabel = "Open helpful setting",
            checklist = buildChecklist(diagnostics)
        )
    }

    private fun buildChecklist(diagnostics: StartupDiagnostics): List<String> {
        val items = mutableListOf<String>()

        if (!diagnostics.notificationPermissionGranted) {
            items += "Allow notifications"
        }
        if (!diagnostics.exactAlarmAllowed) {
            items += "Allow precise reminder times"
        }
        if (!diagnostics.batteryOptimisationDisabled) {
            items += "Turn off battery restriction for RoutineMed"
        }
        if (isHuaweiFamilyDevice()) {
            items += "Allow auto launch"
            items += "Allow background activity"
            items += "Keep RoutineMed running after screen lock"
        } else if (isAggressiveBackgroundDevice()) {
            items += "Allow background running"
            items += "Set battery use to unrestricted if available"
        }

        return items.distinct()
    }

    fun openBestSettings(diagnostics: StartupDiagnostics): String {
        return when {
            !diagnostics.notificationPermissionGranted -> {
                launch(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                "Opening notification settings"
            }

            !diagnostics.exactAlarmAllowed -> {
                launch(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                        data = Uri.parse("package:${context.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                "Opening precise reminder settings"
            }

            !diagnostics.batteryOptimisationDisabled -> {
                openBatterySettings()
                "Opening battery settings"
            }

            openHuaweiStyleBackgroundSettings() -> {
                "Opening background launch settings"
            }

            else -> {
                launch(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.parse("package:${context.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                "Opening app settings"
            }
        }
    }

    private fun isAggressiveBackgroundDevice(): Boolean {
        return manufacturer in setOf(
            "huawei",
            "honor",
            "xiaomi",
            "redmi",
            "oppo",
            "vivo",
            "realme",
            "oneplus"
        )
    }

    private fun isHuaweiFamilyDevice(): Boolean {
        return manufacturer == "huawei" || manufacturer == "honor"
    }

    private fun openBatterySettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val powerManager = context.getSystemService(PowerManager::class.java)
            if (powerManager?.isIgnoringBatteryOptimizations(context.packageName) == false) {
                runCatching {
                    launch(
                        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                            data = Uri.parse("package:${context.packageName}")
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                }.getOrElse {
                    launch(
                        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                }
                return
            }
        }

        launch(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }

    private fun openHuaweiStyleBackgroundSettings(): Boolean {
        if (!isHuaweiFamilyDevice()) return false

        val intents = listOf(
            Intent().setComponent(
                ComponentName(
                    "com.huawei.systemmanager",
                    "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"
                )
            ),
            Intent().setComponent(
                ComponentName(
                    "com.huawei.systemmanager",
                    "com.huawei.systemmanager.optimize.process.ProtectActivity"
                )
            ),
            Intent().setComponent(
                ComponentName(
                    "com.honor.systemmanager",
                    "com.honor.systemmanager.optimize.process.ProtectActivity"
                )
            ),
            Intent().setComponent(
                ComponentName(
                    "com.honor.systemmanager",
                    "com.honor.systemmanager.appcontrol.activity.StartupAppControlActivity"
                )
            )
        )

        return intents.any { intent ->
            runCatching {
                launch(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }.getOrDefault(false)
        }
    }

    private fun launch(intent: Intent) {
        context.startActivity(intent)
    }
}
