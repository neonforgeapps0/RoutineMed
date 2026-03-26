package com.routinemed.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.routinemed.app.data.models.LogStatus
import com.routinemed.app.data.models.Medication
import com.routinemed.app.data.models.RoutineType
import com.routinemed.app.data.models.buildRoutineSlotKey
import com.routinemed.app.data.repository.MedicationRepository
import com.routinemed.app.domain.usecases.LogMedicationActionUseCase
import com.routinemed.app.reminders.ReminderLifecycleState
import com.routinemed.app.reminders.ReminderScheduler
import com.routinemed.app.reminders.ReminderStateManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ReminderActionResult {
    TERMINAL,
    SNOOZED
}

@HiltViewModel
class ReminderViewModel @Inject constructor(
    private val medicationRepository: MedicationRepository,
    private val logMedicationActionUseCase: LogMedicationActionUseCase,
    private val reminderScheduler: ReminderScheduler,
    private val reminderStateManager: ReminderStateManager
) : ViewModel() {

    private val _medication = MutableStateFlow<Medication?>(null)
    val medication: StateFlow<Medication?> = _medication

    private val _routineType = MutableStateFlow(RoutineType.BREAKFAST)
    val routineType: StateFlow<RoutineType> = _routineType
    private val _routineLabel = MutableStateFlow("")

    private val _actionResult = MutableSharedFlow<ReminderActionResult>()
    val actionResult: SharedFlow<ReminderActionResult> = _actionResult.asSharedFlow()

    private var actionCompleted = false

    fun load(medicationId: Long, routineTypeName: String, routineLabel: String = "") {
        viewModelScope.launch {
            _medication.value = medicationRepository.getMedicationById(medicationId)
            _routineType.value = try {
                RoutineType.valueOf(routineTypeName)
            } catch (_: IllegalArgumentException) {
                RoutineType.CUSTOM
            }
            _routineLabel.value = routineLabel
        }
    }

    fun markTaken() {
        if (actionCompleted) return
        actionCompleted = true
        viewModelScope.launch {
            val med = _medication.value ?: run { actionCompleted = false; return@launch }
            logMedicationActionUseCase(
                med.id,
                _routineType.value,
                LogStatus.TAKEN,
                buildRoutineSlotKey(_routineType.value, _routineLabel.value.ifBlank { _routineType.value.displayName })
            )
            reminderStateManager.transitionTo(ReminderLifecycleState.COMPLETED_TAKEN)
            reminderStateManager.markCompleted()
            _actionResult.emit(ReminderActionResult.TERMINAL)
        }
    }

    fun markSkipped() {
        if (actionCompleted) return
        actionCompleted = true
        viewModelScope.launch {
            val med = _medication.value ?: run { actionCompleted = false; return@launch }
            logMedicationActionUseCase(
                med.id,
                _routineType.value,
                LogStatus.SKIPPED,
                buildRoutineSlotKey(_routineType.value, _routineLabel.value.ifBlank { _routineType.value.displayName })
            )
            reminderStateManager.transitionTo(ReminderLifecycleState.COMPLETED_SKIPPED)
            reminderStateManager.markCompleted()
            _actionResult.emit(ReminderActionResult.TERMINAL)
        }
    }

    fun snooze(snoozeMinutes: Int) {
        if (actionCompleted) return
        actionCompleted = true
        viewModelScope.launch {
            val med = _medication.value ?: run { actionCompleted = false; return@launch }
            logMedicationActionUseCase(
                med.id,
                _routineType.value,
                LogStatus.SNOOZED,
                buildRoutineSlotKey(_routineType.value, _routineLabel.value.ifBlank { _routineType.value.displayName })
            )
            reminderScheduler.scheduleSnooze(med, _routineType.value, snoozeMinutes)
            reminderStateManager.transitionTo(ReminderLifecycleState.SNOOZED)
            _actionResult.emit(ReminderActionResult.SNOOZED)
        }
    }
}
