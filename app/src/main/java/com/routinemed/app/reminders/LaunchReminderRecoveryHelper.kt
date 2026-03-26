package com.routinemed.app.reminders

import android.content.Context
import android.content.SharedPreferences
import com.routinemed.app.data.models.LogStatus
import com.routinemed.app.data.models.Medication
import com.routinemed.app.data.models.RoutineType
import com.routinemed.app.data.repository.LogRepository
import com.routinemed.app.data.repository.MedicationRepository
import com.routinemed.app.data.repository.RoutineRepository
import com.routinemed.app.safety.AppDiagnosticsLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LaunchReminderRecoveryHelper @Inject constructor(
    @ApplicationContext private val context: Context,
    private val medicationRepository: MedicationRepository,
    private val routineRepository: RoutineRepository,
    private val logRepository: LogRepository,
    private val reminderScheduler: ReminderScheduler,
    private val notificationHelper: NotificationHelper,
    private val reminderStateManager: ReminderStateManager,
    private val appDiagnosticsLogger: AppDiagnosticsLogger
) {
    companion object {
        private const val TAG = "LaunchReminderRecovery"
        private const val PREFS_NAME = "launch_reminder_recovery"
        private const val KEY_LAST_RECOVERED_SLOT = "last_recovered_slot"
        private const val KEY_LAST_RECOVERED_AT = "last_recovered_at"
        private const val RECOVERY_WINDOW_MS = 90 * 60 * 1000L
    }

    private data class DueSlot(
        val medication: Medication,
        val routineType: RoutineType,
        val routineLabel: String,
        val scheduledAt: Long,
        val slotKey: String
    )

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    suspend fun recoverOnLaunch() {
        runCatching { reminderScheduler.rescheduleAll() }
            .onFailure {
                appDiagnosticsLogger.logFailure(
                    TAG,
                    "Failed to reschedule reminders during app launch recovery",
                    it
                )
            }

        if (reminderStateManager.hasActiveReminder()) {
            appDiagnosticsLogger.logInfo(TAG, "Skipped catch-up because reminder is already active")
            return
        }

        val candidate = findCatchUpCandidate() ?: return
        if (wasRecoveredRecently(candidate.slotKey)) {
            appDiagnosticsLogger.logInfo(
                TAG,
                "Skipped duplicate launch catch-up",
                mapOf("slotKey" to candidate.slotKey)
            )
            return
        }

        notificationHelper.showReminderNotification(
            medicationId = candidate.medication.id,
            medicationName = candidate.medication.name,
            dose = candidate.medication.dose,
            routineType = candidate.routineType.name,
            routineLabel = candidate.routineLabel
        )
        markRecovered(candidate.slotKey)
        appDiagnosticsLogger.logWarning(
            TAG,
            "Recovered recently overdue reminder after app launch",
            mapOf(
                "medicationId" to candidate.medication.id,
                "routineType" to candidate.routineType.name,
                "routineLabel" to candidate.routineLabel,
                "scheduledAt" to SimpleDateFormat("HH:mm", Locale.UK).format(candidate.scheduledAt)
            )
        )
    }

    private suspend fun findCatchUpCandidate(): DueSlot? {
        val now = System.currentTimeMillis()
        val todayLogs = logRepository.getTodayLogsOnce()
        return medicationRepository.getAllActiveMedicationsOnce()
            .flatMap { medication -> buildDueSlots(medication, now) }
            .filterNot { slot ->
                todayLogs.any { log ->
                    log.medicationId == slot.medication.id &&
                        log.routineType == slot.routineType &&
                        log.status != LogStatus.SNOOZED
                }
            }
            .maxByOrNull { it.scheduledAt }
    }

    private suspend fun buildDueSlots(medication: Medication, now: Long): List<DueSlot> {
        val result = mutableListOf<DueSlot>()
        medication.selectedRoutineTypes().forEach { routineType ->
            if (routineType == RoutineType.CUSTOM) {
                medication.customTimesList().forEach { (hour, minute) ->
                    val scheduledAt = slotTimeToday(hour, minute)
                    if (scheduledAt in (now - RECOVERY_WINDOW_MS)..now) {
                        val label = "%02d:%02d".format(hour, minute)
                        result += DueSlot(
                            medication = medication,
                            routineType = routineType,
                            routineLabel = label,
                            scheduledAt = scheduledAt,
                            slotKey = buildSlotKey(medication.id, routineType, label, scheduledAt)
                        )
                    }
                }
            } else {
                val routine = routineRepository.getRoutineByType(routineType) ?: return@forEach
                val scheduledAt = slotTimeToday(routine.hour, routine.minute)
                if (scheduledAt in (now - RECOVERY_WINDOW_MS)..now) {
                    result += DueSlot(
                        medication = medication,
                        routineType = routineType,
                        routineLabel = routineType.displayName,
                        scheduledAt = scheduledAt,
                        slotKey = buildSlotKey(
                            medication.id,
                            routineType,
                            routineType.displayName,
                            scheduledAt
                        )
                    )
                }
            }
        }
        return result
    }

    private fun slotTimeToday(hour: Int, minute: Int): Long {
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun buildSlotKey(
        medicationId: Long,
        routineType: RoutineType,
        routineLabel: String,
        scheduledAt: Long
    ): String {
        val dayKey = SimpleDateFormat("yyyyMMdd", Locale.UK).format(scheduledAt)
        return "$medicationId:${routineType.name}:$routineLabel:$dayKey"
    }

    private fun wasRecoveredRecently(slotKey: String): Boolean {
        val lastSlot = prefs.getString(KEY_LAST_RECOVERED_SLOT, null)
        val lastAt = prefs.getLong(KEY_LAST_RECOVERED_AT, 0L)
        return lastSlot == slotKey && (System.currentTimeMillis() - lastAt) < RECOVERY_WINDOW_MS
    }

    private fun markRecovered(slotKey: String) {
        prefs.edit()
            .putString(KEY_LAST_RECOVERED_SLOT, slotKey)
            .putLong(KEY_LAST_RECOVERED_AT, System.currentTimeMillis())
            .apply()
    }
}
