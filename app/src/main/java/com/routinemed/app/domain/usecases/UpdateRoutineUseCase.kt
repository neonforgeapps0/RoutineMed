package com.routinemed.app.domain.usecases

import com.routinemed.app.data.models.Routine
import com.routinemed.app.data.remote.AuthService
import com.routinemed.app.data.remote.models.AuditActionType
import com.routinemed.app.data.repository.RoutineRepository
import com.routinemed.app.reminders.ReminderScheduler
import com.routinemed.app.safety.AppDiagnosticsLogger
import com.routinemed.app.safety.AuditedMutationExecutor
import javax.inject.Inject

class UpdateRoutineUseCase @Inject constructor(
    private val routineRepository: RoutineRepository,
    private val reminderScheduler: ReminderScheduler,
    private val authService: AuthService,
    private val appDiagnosticsLogger: AppDiagnosticsLogger,
    private val auditedMutationExecutor: AuditedMutationExecutor
) {
    suspend operator fun invoke(routine: Routine) {
        val userId = authService.userId ?: throw IllegalStateException("No signed-in user")
        auditedMutationExecutor.execute(
            targetPatientId = userId,
            actionType = AuditActionType.ROUTINE_CHANGED,
            targetEntityId = { routine.type.name },
            summary = { "Routine '${routine.type.displayName}' time was changed." }
        ) {
            routineRepository.updateRoutine(routine)
            try {
                reminderScheduler.rescheduleAll()
            } catch (e: Exception) {
                appDiagnosticsLogger.logFailure(
                    "RoutineUseCase",
                    "Failed to reschedule reminders after routine change",
                    e,
                    mapOf("routineType" to routine.type.name)
                )
            }
        }
    }
}
