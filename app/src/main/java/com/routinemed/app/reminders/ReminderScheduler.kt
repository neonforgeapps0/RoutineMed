package com.routinemed.app.reminders

import android.app.AlarmManager
import android.app.AlarmManager.AlarmClockInfo
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.routinemed.app.MainActivity
import com.routinemed.app.data.models.Medication
import com.routinemed.app.data.models.RoutineType
import com.routinemed.app.data.repository.MedicationRepository
import com.routinemed.app.data.repository.RoutineRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Calendar
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val medicationRepository: MedicationRepository,
    private val routineRepository: RoutineRepository
) {
    companion object {
        private const val TAG = "ReminderScheduler"
        const val ACTION_REMINDER = "com.routinemed.app.ACTION_REMINDER"
        private const val BACKUP_WORK_TAG = "reminder_backup_work"
        private const val BACKUP_DELAY_MS = 15 * 1000L
        private const val MAX_CUSTOM_TIMES = 4
    }

    private data class ScheduledSlot(
        val routineType: RoutineType,
        val routineLabel: String,
        val requestCode: Int,
        val triggerAtMillis: Long
    )

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    /**
     * Schedule a daily alarm for every selected routine on a medication.
     *
     * Request codes are derived as: (medicationId * 100) + (routineIndex * 10) + customTimeIndex
     * to keep them unique across routines and custom-time slots.
     */
    fun scheduleForMedication(medication: Medication) {
        cancelAllPotentialReminderSlots(medication.id)

        val routineTypes = medication.selectedRoutineTypes()
        val customTimes = medication.customTimesList()
        val slots = mutableListOf<ScheduledSlot>()

        routineTypes.forEachIndexed { routineIndex, routineType ->
            if (routineType == RoutineType.CUSTOM) {
                if (customTimes.isEmpty()) return@forEachIndexed
                customTimes.forEachIndexed { timeIndex, (hour, minute) ->
                    slots += ScheduledSlot(
                        routineType = routineType,
                        routineLabel = "%02d:%02d".format(hour, minute),
                        requestCode = alarmRequestCode(medication.id, routineIndex, timeIndex),
                        triggerAtMillis = nextTriggerTime(hour, minute)
                    )
                }
            } else {
                val routine = runCatching {
                    kotlinx.coroutines.runBlocking { routineRepository.getRoutineByType(routineType) }
                }.getOrNull() ?: return@forEachIndexed

                slots += ScheduledSlot(
                    routineType = routineType,
                    routineLabel = routineType.displayName,
                    requestCode = alarmRequestCode(medication.id, routineIndex),
                    triggerAtMillis = nextTriggerTime(routine.hour, routine.minute)
                )
            }
        }

        slots.sortedWith(compareBy<ScheduledSlot>({ it.triggerAtMillis }, { it.requestCode }))
            .forEachIndexed { index, slot ->
                scheduleAlarm(
                    medication = medication,
                    routineType = slot.routineType,
                    routineLabel = slot.routineLabel,
                    requestCode = slot.requestCode,
                    triggerAtMillis = slot.triggerAtMillis,
                    useAlarmClock = index == 0
                )
                Log.d(
                    TAG,
                    "Scheduled ${slot.routineType.name} alarm for ${medication.name} at ${slot.routineLabel} " +
                        "(code=${slot.requestCode}, alarmClock=${index == 0})"
                )
            }
    }

    /** Schedule a snooze alarm (fires once in [delayMinutes] minutes). */
    fun scheduleSnooze(medication: Medication, routineType: RoutineType, delayMinutes: Int) {
        val triggerAt = System.currentTimeMillis() + (delayMinutes * 60 * 1000L)
        val requestCode = (medication.id + 9000).toInt()
        val pending = buildPendingIntent(medication, routineType, routineType.displayName, requestCode)
        try {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException scheduling snooze for ${medication.name}", e)
        }
    }

    /** Cancel all alarms for a medication (handles both single and multi-routine). */
    fun cancelForMedication(medication: Medication) {
        cancelAllPotentialReminderSlots(medication.id)
        Log.d(TAG, "Cancelled all alarms for ${medication.name}")
    }

    suspend fun rescheduleAll() {
        val medications = medicationRepository.getAllActiveMedicationsOnce()
        medications.forEach { med ->
            cancelForMedication(med)
            scheduleForMedication(med)
        }
        Log.d(TAG, "Rescheduled all ${medications.size} medication alarms")
    }

    suspend fun scheduleAllActiveMedications() {
        val medications = medicationRepository.getAllActiveMedicationsOnce()
        medications.forEach(::scheduleForMedication)
        Log.d(TAG, "Scheduled ${medications.size} active medication alarms from database state")
    }

    fun cancelAllScheduledReminders(medications: List<Medication>) {
        medications.forEach(::cancelForMedication)
        WorkManager.getInstance(context).cancelAllWorkByTag(BACKUP_WORK_TAG)
        Log.d(TAG, "Cancelled all scheduled reminder alarms and backup work")
    }

    private fun alarmRequestCode(medicationId: Long, routineIndex: Int, timeIndex: Int = 0): Int =
        (medicationId * 100 + routineIndex * 10 + timeIndex).toInt()

    private fun cancelAllPotentialReminderSlots(medicationId: Long) {
        val workManager = WorkManager.getInstance(context)
        RoutineType.values().indices.forEach { routineIndex ->
            repeat(MAX_CUSTOM_TIMES) { timeIndex ->
                val requestCode = alarmRequestCode(medicationId, routineIndex, timeIndex)
                PendingIntent.getBroadcast(
                    context,
                    requestCode,
                    Intent(context, AlarmReceiver::class.java).apply {
                        action = ACTION_REMINDER
                    },
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )?.let(alarmManager::cancel)
                PendingIntent.getActivity(
                    context,
                    requestCode,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )?.let(alarmManager::cancel)
                workManager.cancelUniqueWork("wm_backup_$requestCode")
            }
        }
    }

    private fun scheduleAlarm(
        medication: Medication,
        routineType: RoutineType,
        routineLabel: String,
        requestCode: Int,
        triggerAtMillis: Long,
        useAlarmClock: Boolean
    ) {
        val pendingIntent = buildPendingIntent(medication, routineType, routineLabel, requestCode)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                alarmManager.setRepeating(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    AlarmManager.INTERVAL_DAY,
                    pendingIntent
                )
                Log.w(TAG, "Exact alarms not permitted; using inexact for ${medication.name}")
            } else if (useAlarmClock) {
                alarmManager.setAlarmClock(
                    AlarmClockInfo(
                        triggerAtMillis,
                        buildAlarmInfoPendingIntent(medication, routineType, routineLabel, requestCode)
                    ),
                    pendingIntent
                )
            } else {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException scheduling alarm for ${medication.name}", e)
        }

        scheduleWorkManagerBackup(medication, routineType, routineLabel, requestCode, triggerAtMillis)
    }

    /**
     * Enqueues a one-shot WorkManager job that fires shortly after the
     * AlarmManager target time. The worker checks the dedup flag before alerting.
     */
    private fun scheduleWorkManagerBackup(
        medication: Medication,
        routineType: RoutineType,
        routineLabel: String,
        requestCode: Int,
        triggerAtMillis: Long
    ) {
        val delayMs = (triggerAtMillis - System.currentTimeMillis() + BACKUP_DELAY_MS)
            .coerceAtLeast(BACKUP_DELAY_MS)

        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setInputData(
                workDataOf(
                    ReminderWorker.KEY_MEDICATION_ID to medication.id,
                    ReminderWorker.KEY_ROUTINE_TYPE to routineType.name,
                    ReminderWorker.KEY_ROUTINE_LABEL to routineLabel
                )
            )
            .addTag(BACKUP_WORK_TAG)
            .addTag("wm_backup_$requestCode")
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            "wm_backup_$requestCode",
            ExistingWorkPolicy.REPLACE,
            request
        )
        Log.d(TAG, "WorkManager backup scheduled for '${medication.name}' in ${delayMs / 1000}s")
    }

    private fun buildPendingIntent(
        medication: Medication,
        routineType: RoutineType,
        routineLabel: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_REMINDER
            putExtra(NotificationHelper.EXTRA_MEDICATION_ID, medication.id)
            putExtra(NotificationHelper.EXTRA_ROUTINE_TYPE, routineType.name)
            putExtra(NotificationHelper.EXTRA_ROUTINE_LABEL, routineLabel)
            putExtra(NotificationHelper.EXTRA_MEDICATION_NAME, medication.name)
            putExtra(NotificationHelper.EXTRA_DOSE, medication.dose)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildAlarmInfoPendingIntent(
        medication: Medication,
        routineType: RoutineType,
        routineLabel: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(NotificationHelper.EXTRA_MEDICATION_ID, medication.id)
            putExtra(NotificationHelper.EXTRA_ROUTINE_TYPE, routineType.name)
            putExtra(NotificationHelper.EXTRA_ROUTINE_LABEL, routineLabel)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun nextTriggerTime(hour: Int, minute: Int): Long {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= System.currentTimeMillis()) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }
}
