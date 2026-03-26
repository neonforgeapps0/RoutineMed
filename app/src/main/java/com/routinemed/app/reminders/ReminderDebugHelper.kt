package com.routinemed.app.reminders

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.routinemed.app.data.models.Medication
import com.routinemed.app.data.models.RoutineType
import com.routinemed.app.data.models.RoutineType.BREAKFAST
import com.routinemed.app.data.remote.AuthService
import com.routinemed.app.data.remote.FirestoreService
import com.routinemed.app.data.repository.MedicationRepository
import com.routinemed.app.data.repository.RoutineRepository
import com.routinemed.app.data.sync.SyncManager
import com.routinemed.app.safety.AppDiagnosticsHelper
import com.routinemed.app.safety.RestoreStateStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReminderDebugHelper @Inject constructor(
    @ApplicationContext private val context: Context,
    private val authService: AuthService,
    private val firestoreService: FirestoreService,
    private val reminderStateManager: ReminderStateManager,
    private val medicationRepository: MedicationRepository,
    private val routineRepository: RoutineRepository,
    private val syncManager: SyncManager,
    private val notificationHelper: NotificationHelper,
    private val appDiagnosticsHelper: AppDiagnosticsHelper,
    private val restoreStateStore: RestoreStateStore
) {
    companion object {
        private const val TAG = "ReminderDebug"
    }

    suspend fun forceTriggerReminderNow(medicationId: Long = -1L): String {
        val med = resolveMedication(medicationId) ?: run {
            Log.w(TAG, "forceTriggerReminderNow: no active medication found")
            return "No active medication available for testing"
        }

        Log.d(TAG, "forceTriggerReminderNow: triggering for '${med.name}' (id=${med.id})")
        startReminderService(med.id, med.name, med.dose, BREAKFAST.name, BREAKFAST.displayName)
        return "Test reminder started for ${med.name}"
    }

    fun simulateMaxEscalation() {
        val target = ReminderForegroundService.MAX_ESCALATIONS
        val current = reminderStateManager.getEscalationCount()
        val increments = (target - current).coerceAtLeast(0)
        repeat(increments) { reminderStateManager.incrementEscalation() }
        Log.d(TAG, "simulateMaxEscalation: escalation count set to ${reminderStateManager.getEscalationCount()}")
    }

    fun simulateBootRecovery(
        medicationId: Long = 9999L,
        medicationName: String = "Debug Medication",
        dose: String = "1 tablet",
        routineType: String = RoutineType.BREAKFAST.name,
        routineLabel: String = RoutineType.BREAKFAST.displayName
    ) {
        Log.d(TAG, "simulateBootRecovery: writing fake ACTIVE reminder and starting service")
        reminderStateManager.setActiveReminder(medicationId, medicationName, dose, routineType, routineLabel)

        val serviceIntent = Intent(context, ReminderForegroundService::class.java).apply {
            putExtra(NotificationHelper.EXTRA_MEDICATION_ID, medicationId)
            putExtra(NotificationHelper.EXTRA_MEDICATION_NAME, medicationName)
            putExtra(NotificationHelper.EXTRA_DOSE, dose)
            putExtra(NotificationHelper.EXTRA_ROUTINE_TYPE, routineType)
            putExtra(NotificationHelper.EXTRA_ROUTINE_LABEL, routineLabel)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(serviceIntent)
        } else {
            context.startService(serviceIntent)
        }
    }

    fun simulateProcessDeathRecovery() {
        val hasActive = reminderStateManager.hasActiveReminder()
        val state = reminderStateManager.currentState()
        val medId = reminderStateManager.getActiveMedicationId()
        val medName = reminderStateManager.getActiveMedicationName()
        val escalation = reminderStateManager.getEscalationCount()
        val lastEscMs = reminderStateManager.getLastEscalationTime()
        val elapsed = if (lastEscMs > 0) (System.currentTimeMillis() - lastEscMs) / 1000 else -1L
        val remaining = if (elapsed >= 0) ((5 * 60) - elapsed).coerceAtLeast(0) else -1L

        Log.d(
            TAG,
            """
            simulateProcessDeathRecovery
            hasActiveReminder  = $hasActive
            currentState       = $state
            medicationId       = $medId
            medicationName     = $medName
            escalationCount    = $escalation
            secondsSinceLastEsc= $elapsed
            secondsUntilNext   = $remaining
            Would recover?     = ${hasActive && state == ReminderLifecycleState.ACTIVE}
            """.trimIndent()
        )
    }

    fun simulateDuplicateAlarm(medicationId: Long = 9999L) {
        Log.d(TAG, "simulateDuplicateAlarm: firing first alarm for medicationId=$medicationId")
        reminderStateManager.markAlarmFired(medicationId)
        val isDropped = reminderStateManager.isAlreadyActiveFor(medicationId)
        Log.d(
            TAG,
            "simulateDuplicateAlarm: second alarm isAlreadyActiveFor=$isDropped " +
                "(expected false if not yet ACTIVE, true if service is running)"
        )
    }

    fun dumpState(): String {
        Log.d(
            TAG,
            """
            ReminderStateManager dump
            hasActiveReminder  = ${reminderStateManager.hasActiveReminder()}
            currentState       = ${reminderStateManager.currentState()}
            medicationId       = ${reminderStateManager.getActiveMedicationId()}
            medicationName     = ${reminderStateManager.getActiveMedicationName()}
            dose               = ${reminderStateManager.getActiveMedicationDose()}
            routineType        = ${reminderStateManager.getActiveRoutineType()}
            routineLabel       = ${reminderStateManager.getActiveRoutineLabel()}
            escalationCount    = ${reminderStateManager.getEscalationCount()}
            lastEscalationTime = ${reminderStateManager.getLastEscalationTime()}
            caregiverAlertSent = ${reminderStateManager.wasCaregiverAlertSent()}
            reminderStartTime  = ${reminderStateManager.getReminderStartTime()}
            """.trimIndent()
        )
        return reminderStateManager.debugSummary()
    }

    fun runIntegrityCheckNow(): Boolean {
        return try {
            val request = OneTimeWorkRequestBuilder<ReminderIntegrityWorker>().build()
            WorkManager.getInstance(context).enqueue(request)
            Log.d(TAG, "runIntegrityCheckNow: enqueued ReminderIntegrityWorker")
            true
        } catch (e: Exception) {
            Log.e(TAG, "runIntegrityCheckNow: failed to enqueue ReminderIntegrityWorker", e)
            false
        }
    }

    suspend fun forceStaleActiveReminder(): String {
        val med = ensureReminderSeeded() ?: return "No active medication available for testing"
        val now = System.currentTimeMillis()
        reminderStateManager.debugOverrideActiveReminder(
            reminderStartTime = now - (20 * 60 * 1000L),
            escalationCount = 1,
            lastEscalationTime = now - (12 * 60 * 1000L),
            lastServiceHeartbeatTime = now - (7 * 60 * 1000L),
            state = ReminderLifecycleState.ACTIVE,
            isCompleted = false,
            caregiverAlertSent = false
        )
        stopReminderSurface(med.id)
        Log.d(TAG, "forceStaleActiveReminder: prepared stale ACTIVE reminder for '${med.name}'")
        return "Stale reminder prepared for ${med.name}"
    }

    suspend fun forceHardTimeoutScenario(): String {
        val med = ensureReminderSeeded() ?: return "No active medication available for testing"
        val now = System.currentTimeMillis()
        reminderStateManager.debugOverrideActiveReminder(
            reminderStartTime = now - ReminderForegroundService.HARD_TIMEOUT_MS - 60_000L,
            escalationCount = ReminderForegroundService.MAX_ESCALATIONS,
            lastEscalationTime = now - (2 * 60 * 1000L),
            lastServiceHeartbeatTime = now - (2 * 60 * 1000L),
            state = ReminderLifecycleState.ACTIVE,
            isCompleted = false,
            caregiverAlertSent = false
        )
        stopReminderSurface(med.id)
        val queued = runIntegrityCheckNow()
        Log.d(TAG, "forceHardTimeoutScenario: prepared timeout ACTIVE reminder for '${med.name}', queued=$queued")
        return if (queued) {
            "90-minute timeout scenario queued for ${med.name}"
        } else {
            "Timeout scenario prepared, but integrity check failed to queue"
        }
    }

    suspend fun dumpCaregiverPermissionSummary(): String {
        val snapshot = appDiagnosticsHelper.loadSnapshot()
        Log.d(TAG, "dumpCaregiverPermissionSummary: ${snapshot.caregiverPermissionSummary}")
        return "Caregiver permissions: ${snapshot.caregiverPermissionSummary}"
    }

    suspend fun dumpCurrentLinkState(): String {
        val userId = authService.userId ?: return "No signed-in user"
        val summary = firestoreService.debugDumpLinkState(userId)
        Log.d(TAG, "dumpCurrentLinkState: $summary")
        return summary
    }

    suspend fun debugGenerateInviteCode(): String {
        val userId = authService.userId ?: return "No signed-in user"
        val expiry = System.currentTimeMillis() + (24 * 60 * 60 * 1000L)
        val result = firestoreService.generateAndWriteInviteCode(userId, expiry)
        val message = if (result.code != null) {
            "Invite code generated: ${result.code}"
        } else {
            "Invite code failed: ${result.errorDetail.orEmpty().ifBlank { "unknown error" }}"
        }
        Log.d(TAG, "debugGenerateInviteCode: $message")
        return message
    }

    suspend fun dumpRemoteMedicationSummary(): String {
        val userId = authService.userId ?: return "No signed-in user"
        val userRoles = firestoreService.getUser(userId)?.roles.orEmpty().toSet()
        val summary = when {
            "CAREGIVER" in userRoles -> {
                firestoreService.debugDumpCaregiverPatientMedicationReads(userId)
            }
            else -> {
                firestoreService.debugDumpRemoteMedications(userId)
            }
        }
        Log.d(TAG, "dumpRemoteMedicationSummary: $summary")
        return summary
    }

    fun forceSyncNow(): String {
        return try {
            syncManager.triggerImmediateSync()
            Log.d(TAG, "forceSyncNow: queued immediate sync")
            "Immediate sync queued"
        } catch (e: Exception) {
            Log.e(TAG, "forceSyncNow: failed to queue immediate sync", e)
            "Could not queue immediate sync"
        }
    }

    suspend fun dumpSavedMedicationSchedules(): String {
        val medications = medicationRepository.getAllActiveMedicationsOnce()
        if (medications.isEmpty()) {
            Log.d(TAG, "dumpSavedMedicationSchedules: no active medications")
            return "No active medications saved"
        }

        val formatter = SimpleDateFormat("HH:mm", Locale.UK)
        val lines = mutableListOf<String>()
        medications.sortedBy { it.id }.forEach { medication ->
            val selectedTypes = medication.selectedRoutineTypes()
            val customTimes = medication.customTimesList()
            val slots = selectedTypes.flatMap { routineType ->
                when (routineType) {
                    RoutineType.CUSTOM -> {
                        customTimes.mapIndexed { index, (hour, minute) ->
                            val label = "%02d:%02d".format(hour, minute)
                            val next = formatter.format(nextTriggerTime(hour, minute))
                            "#${medication.id} ${medication.name} CUSTOM[$index] $label -> next $next"
                        }
                    }

                    else -> {
                        val routine = routineRepository.getRoutineByType(routineType)
                        listOf(
                            "#${medication.id} ${medication.name} ${routineType.name} " +
                                "${routine?.let { "%02d:%02d".format(it.hour, it.minute) } ?: "missing"} -> next " +
                                "${routine?.let { formatter.format(nextTriggerTime(it.hour, it.minute)) } ?: "unknown"}"
                        )
                    }
                }
            }

            if (slots.isEmpty()) {
                lines += "#${medication.id} ${medication.name} has no schedulable slots"
            } else {
                lines += slots
            }
        }

        val summary = lines.joinToString(" | ")
        Log.d(TAG, "dumpSavedMedicationSchedules: $summary")
        return summary.take(500)
    }

    suspend fun dumpLocalMedicationSummary(): String {
        val medications = medicationRepository.getAllMedicationsOnce()
        if (medications.isEmpty()) {
            Log.d(TAG, "dumpLocalMedicationSummary: no local medications")
            return "Local medications: none"
        }

        val summary = buildString {
            append("Local medications: ")
            append(medications.size)
            append(" | ")
            append(
                medications.sortedBy { it.id }.joinToString(" | ") { medication ->
                    "#${medication.id}:${medication.name}:${if (medication.isActive) "ACTIVE" else "INACTIVE"}"
                }
            )
        }.take(500)

        Log.d(TAG, "dumpLocalMedicationSummary: $summary")
        return summary
    }

    suspend fun forceReconcileRemoteMedications(): String {
        val userId = authService.userId ?: return "No signed-in user"
        val localMedications = medicationRepository.getAllActiveMedicationsOnce()
        val deactivated = firestoreService.forceRebuildRemoteMedicationMirror(userId, localMedications)
        syncManager.triggerImmediateSync()
        val activeCount = localMedications.size
        val message = "Remote medication rebuild queued. Reset $deactivated remote item(s); active local count is $activeCount."
        Log.d(TAG, "forceReconcileRemoteMedications: $message")
        return message
    }

    fun dumpLastRestoreResult(): String {
        val restore = restoreStateStore.getLastRestoreResult()
        Log.d(TAG, "dumpLastRestoreResult: ${restore.status} - ${restore.summary}")
        return "Last restore: ${restore.status} - ${restore.summary}"
    }

    private suspend fun ensureReminderSeeded(): Medication? {
        val active = reminderStateManager.getActiveReminder()
        if (active != null) {
            return medicationRepository.getMedicationById(active.medicationId)
                ?: Medication(
                    id = active.medicationId,
                    name = active.medicationName,
                    dose = active.dose,
                    routineType = BREAKFAST
                )
        }

        val med = resolveMedication(-1L) ?: return null
        reminderStateManager.setActiveReminder(
            medicationId = med.id,
            medicationName = med.name,
            dose = med.dose,
            routineType = BREAKFAST.name,
            routineLabel = BREAKFAST.displayName
        )
        return med
    }

    private suspend fun resolveMedication(medicationId: Long): Medication? {
        return if (medicationId > 0) {
            medicationRepository.getMedicationById(medicationId)
        } else {
            medicationRepository.getAllActiveMedicationsOnce().firstOrNull()
        }
    }

    private fun startReminderService(
        medicationId: Long,
        medicationName: String,
        dose: String,
        routineType: String,
        routineLabel: String
    ) {
        val serviceIntent = Intent(context, ReminderForegroundService::class.java).apply {
            putExtra(NotificationHelper.EXTRA_MEDICATION_ID, medicationId)
            putExtra(NotificationHelper.EXTRA_MEDICATION_NAME, medicationName)
            putExtra(NotificationHelper.EXTRA_DOSE, dose)
            putExtra(NotificationHelper.EXTRA_ROUTINE_TYPE, routineType)
            putExtra(NotificationHelper.EXTRA_ROUTINE_LABEL, routineLabel)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(serviceIntent)
        } else {
            context.startService(serviceIntent)
        }
    }

    private fun stopReminderSurface(medicationId: Long) {
        notificationHelper.cancelNotification(medicationId)
        context.stopService(Intent(context, ReminderForegroundService::class.java))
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
