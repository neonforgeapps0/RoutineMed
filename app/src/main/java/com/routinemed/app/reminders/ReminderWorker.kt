package com.routinemed.app.reminders

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.routinemed.app.data.repository.MedicationRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class ReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val medicationRepository: MedicationRepository,
    private val notificationHelper: NotificationHelper,
    private val reminderStateManager: ReminderStateManager
) : CoroutineWorker(context, params) {

    companion object {
        const val KEY_MEDICATION_ID = "medication_id"
        const val KEY_ROUTINE_TYPE = "routine_type"
        const val KEY_ROUTINE_LABEL = "routine_label"
        private const val TAG = "ReminderWorker"
    }

    override suspend fun doWork(): Result {
        val medicationId = inputData.getLong(KEY_MEDICATION_ID, -1L)
        if (medicationId < 0) return Result.failure()

        if (reminderStateManager.wasAlarmFiredRecently(medicationId)) {
            Log.d(TAG, "Dedup: alarm fired recently for medicationId=$medicationId, backup skipped")
            return Result.success()
        }

        val medication = medicationRepository.getMedicationById(medicationId)
        if (medication == null || !medication.isActive) {
            Log.w(TAG, "Medication $medicationId not found or inactive, backup skipped")
            return Result.success()
        }

        val routineTypeName = inputData.getString(KEY_ROUTINE_TYPE) ?: medication.routineType.name
        val routineLabel = inputData.getString(KEY_ROUTINE_LABEL) ?: medication.routineType.displayName
        val reminderId = "${medication.id}:$routineTypeName:$routineLabel"

        if (!reminderStateManager.tryActivateReminder(
                reminderId = reminderId,
                medicationId = medication.id,
                medicationName = medication.name,
                dose = medication.dose,
                routineType = routineTypeName,
                routineLabel = routineLabel
            )
        ) {
            Log.w(TAG, "Duplicate worker trigger dropped for reminderId=$reminderId")
            return Result.success()
        }

        Log.w(TAG, "Backup worker triggered for '${medication.name}', AlarmManager alarm was missed")

        val serviceIntent = Intent(applicationContext, ReminderForegroundService::class.java).apply {
            putExtra(NotificationHelper.EXTRA_MEDICATION_ID, medication.id)
            putExtra(NotificationHelper.EXTRA_MEDICATION_NAME, medication.name)
            putExtra(NotificationHelper.EXTRA_DOSE, medication.dose)
            putExtra(NotificationHelper.EXTRA_ROUTINE_TYPE, routineTypeName)
            putExtra(NotificationHelper.EXTRA_ROUTINE_LABEL, routineLabel)
        }

        val serviceStarted = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                applicationContext.startForegroundService(serviceIntent)
            } else {
                applicationContext.startService(serviceIntent)
            }
            Log.d(TAG, "Foreground service started by backup worker for '${medication.name}'")
            true
        } catch (e: Exception) {
            reminderStateManager.clearActiveReminder()
            Log.w(TAG, "Could not start foreground service from worker, using notification fallback", e)
            false
        }

        if (!serviceStarted) {
            notificationHelper.showReminderNotification(
                medicationId = medication.id,
                medicationName = medication.name,
                dose = medication.dose,
                routineType = routineTypeName,
                routineLabel = routineLabel
            )
        }

        return Result.success()
    }
}
