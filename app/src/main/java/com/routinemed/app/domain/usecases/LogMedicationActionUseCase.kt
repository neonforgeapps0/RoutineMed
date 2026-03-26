package com.routinemed.app.domain.usecases

import com.routinemed.app.data.models.LogEntry
import com.routinemed.app.data.models.LogStatus
import com.routinemed.app.data.models.RoutineType
import com.routinemed.app.data.models.buildRoutineSlotKey
import com.routinemed.app.data.remote.AuthService
import com.routinemed.app.data.remote.FirestoreService
import com.routinemed.app.data.repository.MedicationRepository
import com.routinemed.app.data.repository.LogRepository
import com.routinemed.app.data.sync.SyncManager
import javax.inject.Inject

class LogMedicationActionUseCase @Inject constructor(
    private val logRepository: LogRepository,
    private val authService: AuthService,
    private val firestoreService: FirestoreService,
    private val medicationRepository: MedicationRepository,
    private val syncManager: SyncManager
) {
    suspend operator fun invoke(
        medicationId: Long,
        routineType: RoutineType,
        status: LogStatus,
        routineSlotKey: String = buildRoutineSlotKey(routineType)
    ): Long {
        val entry = LogEntry(
            medicationId = medicationId,
            routineType = routineType,
            routineSlotKey = routineSlotKey,
            status = status,
            timestamp = System.currentTimeMillis()
        )
        val entryId = logRepository.addLog(entry)
        val savedEntry = entry.copy(id = entryId)
        val medicationName = medicationRepository.getMedicationById(medicationId)?.name.orEmpty()
        authService.userId?.let { userId ->
            runCatching {
                firestoreService.syncLog(userId, savedEntry, medicationName)
            }
            syncManager.triggerImmediateSync()
        }
        return entryId
    }
}
