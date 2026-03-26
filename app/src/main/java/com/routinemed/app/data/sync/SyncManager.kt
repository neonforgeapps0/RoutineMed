package com.routinemed.app.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.routinemed.app.data.remote.AuthService
import com.routinemed.app.data.remote.FirestoreService
import com.routinemed.app.data.repository.LogRepository
import com.routinemed.app.data.repository.MedicationRepository
import com.routinemed.app.safety.AppDiagnosticsLogger
import com.routinemed.app.safety.RemoteMedicationMirrorCoordinator
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Periodically pushes local Room data to Firestore (offline-first sync).
 * All writes still go to Room first for immediate local availability.
 */
@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val authService: AuthService,
    private val firestoreService: FirestoreService,
    private val medicationRepository: MedicationRepository,
    private val logRepository: LogRepository,
    private val appDiagnosticsLogger: AppDiagnosticsLogger,
    private val remoteMedicationMirrorCoordinator: RemoteMedicationMirrorCoordinator
) : CoroutineWorker(context, params) {
    companion object {
        private const val ORPHAN_REMOTE_GRACE_MS = 5 * 60 * 1000L
    }

    override suspend fun doWork(): Result {
        val userId = authService.userId ?: return Result.success() // not signed in, skip

        return try {
            // Firestore only needs currently active medications for caregiver reads.
            // Keeping inactive local history out of the remote mirror avoids ghost meds.
            val meds = medicationRepository.getAllActiveMedicationsOnce()
            meds.forEach { firestoreService.syncMedication(userId, it) }
            firestoreService.deactivateStaleOrphanedRemoteMedications(
                userId = userId,
                localMedicationIds = meds.map { it.id.toString() }.toSet(),
                staleBeforeMs = System.currentTimeMillis() - ORPHAN_REMOTE_GRACE_MS
            )
            firestoreService.updateActiveMedicationCount(userId, meds.count { it.isActive })

            // Sync recent logs (last 50)
            val logs = logRepository.getRecentLogsOnce(50)
            logs.forEach { log ->
                val medicationName = medicationRepository.getMedicationById(log.medicationId)?.name.orEmpty()
                firestoreService.syncLog(userId, log, medicationName)
            }

            remoteMedicationMirrorCoordinator.syncFromRemote(userId)

            Result.success()
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure("SyncWorker", "Background sync failed", e)
            Result.retry()
        }
    }
}

@Singleton
class SyncManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val SYNC_WORK_NAME = "routinemed_sync"
        private const val IMMEDIATE_SYNC_WORK_NAME = "routinemed_sync_now"
    }

    /** Schedule periodic background sync every 15 minutes. */
    fun schedulePeriodic() {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            SYNC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun triggerImmediateSync() {
        val request = OneTimeWorkRequestBuilder<SyncWorker>().build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            IMMEDIATE_SYNC_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    /** Cancel all scheduled syncs (e.g. on sign-out). */
    fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(SYNC_WORK_NAME)
        WorkManager.getInstance(context).cancelUniqueWork(IMMEDIATE_SYNC_WORK_NAME)
    }
}
