package com.routinemed.app.services

import com.routinemed.app.data.remote.FirestoreService
import com.routinemed.app.safety.AppDiagnosticsLogger
import com.routinemed.app.safety.RemoteMedicationMirrorCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MedicationSyncMonitor @Inject constructor(
    private val firestoreService: FirestoreService,
    private val remoteMedicationMirrorCoordinator: RemoteMedicationMirrorCoordinator,
    private val appDiagnosticsLogger: AppDiagnosticsLogger
) {
    companion object {
        private const val TAG = "MedicationSyncMonitor"
    }

    private var job: Job? = null

    fun start(scope: CoroutineScope, userId: String) {
        stop()
        job = scope.launch {
            firestoreService.observeMedicationDocuments(userId).collectLatest { documents ->
                runCatching {
                    remoteMedicationMirrorCoordinator.applyRemoteSnapshot(userId, documents)
                }.onFailure { error ->
                    appDiagnosticsLogger.logFailure(
                        TAG,
                        "Live medication mirror apply failed",
                        error,
                        mapOf("userId" to userId)
                    )
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }
}
