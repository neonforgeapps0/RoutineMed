package com.routinemed.app

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.routinemed.app.accessibility.TTSManager
import com.routinemed.app.data.preferences.UserPreferences
import com.routinemed.app.reminders.NotificationHelper
import com.routinemed.app.ui.screens.ReminderScreen
import com.routinemed.app.ui.theme.RoutineMedTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class ReminderActivity : ComponentActivity() {

    @Inject lateinit var notificationHelper: NotificationHelper
    @Inject lateinit var ttsManager: TTSManager
    @Inject lateinit var userPreferences: UserPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val medicationId = intent.getLongExtra(NotificationHelper.EXTRA_MEDICATION_ID, -1L)
        val routineType = intent.getStringExtra(NotificationHelper.EXTRA_ROUTINE_TYPE) ?: "BREAKFAST"
        val routineLabel = intent.getStringExtra(NotificationHelper.EXTRA_ROUTINE_LABEL) ?: routineType
        val medicationName = intent.getStringExtra(NotificationHelper.EXTRA_MEDICATION_NAME) ?: ""
        val dose = intent.getStringExtra(NotificationHelper.EXTRA_DOSE) ?: ""

        setContent {
            val darkMode by userPreferences.darkMode.collectAsStateWithLifecycle(false)
            val textScale by userPreferences.textSizeScale.collectAsStateWithLifecycle(1.0f)
            val ttsEnabled by userPreferences.ttsEnabled.collectAsStateWithLifecycle(true)
            val snoozeMinutes by userPreferences.snoozeMinutes.collectAsStateWithLifecycle(10)

            if (ttsEnabled && medicationName.isNotBlank()) {
                ttsManager.speakReminder(medicationName, dose, routineLabel)
            }

            RoutineMedTheme(darkTheme = darkMode, textScale = textScale) {
                ReminderScreen(
                    medicationId = medicationId,
                    routineTypeName = routineType,
                    routineLabel = routineLabel,
                    snoozeMinutes = snoozeMinutes,
                    onActionComplete = {
                        notificationHelper.cancelNotification(medicationId)
                        startActivity(
                            Intent(this@ReminderActivity, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                            }
                        )
                        finish()
                    }
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        ttsManager.stop()
    }
}
