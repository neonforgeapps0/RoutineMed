package com.routinemed.app.reminders

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.routinemed.app.data.repository.MedicationRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Reschedules the next day's exact alarm for a specific medication
 * after the AlarmReceiver fires (since setExactAndAllowWhileIdle is one-shot).
 */
@HiltWorker
class RescheduleWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val medicationRepository: MedicationRepository,
    private val reminderScheduler: ReminderScheduler
) : CoroutineWorker(context, params) {

    companion object {
        private const val TAG = "RescheduleWorker"
    }

    override suspend fun doWork(): Result {
        val medicationId = inputData.getLong(ReminderWorker.KEY_MEDICATION_ID, -1L)
        if (medicationId < 0) return Result.failure()

        val medication = medicationRepository.getMedicationById(medicationId)
        if (medication == null || !medication.isActive) {
            Log.w(TAG, "Medication $medicationId not found or inactive — skipping reschedule")
            return Result.success()
        }

        reminderScheduler.scheduleForMedication(medication)
        Log.d(TAG, "Rescheduled next alarm for ${medication.name}")
        return Result.success()
    }
}
