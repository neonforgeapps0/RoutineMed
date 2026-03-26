package com.routinemed.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.routinemed.app.data.models.Routine
import com.routinemed.app.data.models.RoutineType
import com.routinemed.app.data.preferences.UserPreferences
import com.routinemed.app.data.remote.AuthService
import com.routinemed.app.data.repository.RoutineRepository
import com.routinemed.app.domain.usecases.UpdateRoutineUseCase
import com.routinemed.app.reminders.ReminderDebugHelper
import com.routinemed.app.safety.AppDiagnosticsHelper
import com.routinemed.app.safety.DiagnosticsSnapshot
import com.routinemed.app.safety.AppStartupValidator
import com.routinemed.app.safety.DeviceReliabilitySettingsHelper
import com.routinemed.app.safety.ReliabilityHelpUiState
import com.routinemed.app.safety.StartupDiagnostics
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val userPreferences: UserPreferences,
    private val authService: AuthService,
    private val routineRepository: RoutineRepository,
    private val updateRoutineUseCase: UpdateRoutineUseCase,
    private val reminderDebugHelper: ReminderDebugHelper,
    private val appStartupValidator: AppStartupValidator,
    private val appDiagnosticsHelper: AppDiagnosticsHelper,
    private val deviceReliabilitySettingsHelper: DeviceReliabilitySettingsHelper
) : ViewModel() {
    val userRoles: StateFlow<Set<String>> = userPreferences.userRoles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), setOf("PATIENT"))

    val currentMode: StateFlow<String> = userPreferences.currentMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "PATIENT")

    val userDisplayName: StateFlow<String> = userPreferences.userDisplayName
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    val textSizeScale: StateFlow<Float> = userPreferences.textSizeScale
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 1.0f)

    val darkMode: StateFlow<Boolean> = userPreferences.darkMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val ttsEnabled: StateFlow<Boolean> = userPreferences.ttsEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val snoozeMinutes: StateFlow<Int> = userPreferences.snoozeMinutes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 10)

    val routines: StateFlow<List<Routine>> = routineRepository.getAllRoutines()
        .map { list -> list.sortedBy { it.type.ordinal } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _startupDiagnostics = MutableStateFlow(
        StartupDiagnostics(
            notificationPermissionGranted = true,
            exactAlarmAllowed = true,
            batteryOptimisationDisabled = true,
            authSessionConsistent = true,
            integrityWorkerHealthy = true,
            caregiverPermissionMappingHealthy = true,
            lastRestoreStatus = "NONE",
            reminderSchedulerStatus = "UNKNOWN"
        )
    )
    val startupDiagnostics: StateFlow<StartupDiagnostics> = _startupDiagnostics

    private val _reliabilityHelp = MutableStateFlow(ReliabilityHelpUiState())
    val reliabilityHelp: StateFlow<ReliabilityHelpUiState> = _reliabilityHelp

    private val _debugDiagnostics = MutableStateFlow(
        DiagnosticsSnapshot(
            activeReminder = "Unavailable",
            syncStatus = "Unavailable",
            exactAlarmAllowed = true,
            batteryOptimisationDisabled = true,
            auditAppendOnlyExpected = true,
            reminderHardTimeoutMinutes = 90,
            authState = "Unknown",
            linkedPatientCount = 0,
            linkedCaregiverCount = 0,
            caregiverPermissionSummary = "Unknown",
            lastRestoreSummary = "Unknown",
            reminderSchedulerSummary = "Unknown"
        )
    )
    val debugDiagnostics: StateFlow<DiagnosticsSnapshot> = _debugDiagnostics

    private val _debugActionMessage = MutableStateFlow<String?>(null)
    val debugActionMessage: StateFlow<String?> = _debugActionMessage

    private val _uiMessage = MutableStateFlow<String?>(null)
    val uiMessage: StateFlow<String?> = _uiMessage

    private val _debugReport = MutableStateFlow("")
    val debugReport: StateFlow<String> = _debugReport

    private val _showDebugReportDialog = MutableStateFlow(false)
    val showDebugReportDialog: StateFlow<Boolean> = _showDebugReportDialog

    private val _debugMenuUnlocked = MutableStateFlow(false)
    val debugMenuUnlocked: StateFlow<Boolean> = _debugMenuUnlocked
    private var debugTapCount = 0

    init {
        refreshDiagnostics()
    }

    fun onSettingsTitleTapped() {
        debugTapCount++
        if (debugTapCount >= 7) {
            debugTapCount = 0
            if (!_debugMenuUnlocked.value) {
                _debugMenuUnlocked.value = true
                _uiMessage.value = "Developer tools unlocked for this session."
            }
        }
    }

    fun hideDebugMenu() {
        debugTapCount = 0
        _debugMenuUnlocked.value = false
    }

    fun setTextSizeScale(scale: Float) {
        viewModelScope.launch { userPreferences.setTextSizeScale(scale) }
    }

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch { userPreferences.setDarkMode(enabled) }
    }

    fun setTtsEnabled(enabled: Boolean) {
        viewModelScope.launch { userPreferences.setTtsEnabled(enabled) }
    }

    fun setSnoozeMinutes(minutes: Int) {
        viewModelScope.launch { userPreferences.setSnoozeMinutes(minutes) }
    }

    fun setCurrentMode(mode: String) {
        viewModelScope.launch { userPreferences.setCurrentMode(mode) }
    }

    fun updateRoles(patientEnabled: Boolean, caregiverEnabled: Boolean) {
        if (!patientEnabled && !caregiverEnabled) {
            _uiMessage.value = "Please keep at least one role turned on."
            return
        }

        viewModelScope.launch {
            val updatedRoles = buildSet {
                if (patientEnabled) add("PATIENT")
                if (caregiverEnabled) add("CAREGIVER")
            }

            userPreferences.setUserRoles(updatedRoles)
            authService.saveRoles(
                userId = authService.userId ?: return@launch,
                roles = updatedRoles.toList()
            )

            val nextMode = when {
                currentMode.value == "CAREGIVER" && caregiverEnabled -> "CAREGIVER"
                currentMode.value == "PATIENT" && patientEnabled -> "PATIENT"
                caregiverEnabled -> "CAREGIVER"
                else -> "PATIENT"
            }
            userPreferences.setCurrentMode(nextMode)
            _uiMessage.value = if (caregiverEnabled && patientEnabled) {
                "Both patient and caregiver access are turned on."
            } else if (caregiverEnabled) {
                "Caregiver access is turned on."
            } else {
                "Patient access is turned on."
            }
        }
    }

    fun updateDisplayName(name: String) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) {
            _uiMessage.value = "Please enter a name first."
            return
        }

        viewModelScope.launch {
            val userId = authService.userId
            if (userId == null) {
                _uiMessage.value = "Please sign in again to update your name."
                return@launch
            }

            val saved = authService.updateDisplayName(userId, trimmed)
            if (saved) {
                userPreferences.setUserDisplayName(trimmed)
                _uiMessage.value = "Your name has been updated."
                refreshDiagnostics()
            } else {
                _uiMessage.value = "Could not update your name right now. Please try again."
            }
        }
    }

    fun updateRoutineTime(type: RoutineType, hour: Int, minute: Int) {
        viewModelScope.launch {
            val existing = routineRepository.getRoutineByType(type)
            if (existing != null) {
                updateRoutineUseCase(existing.copy(hour = hour, minute = minute))
            }
        }
    }

    fun runIntegrityCheckNow(): Boolean {
        return reminderDebugHelper.runIntegrityCheckNow()
    }

    fun forceTestReminderNow() {
        viewModelScope.launch {
            setDebugOutput(reminderDebugHelper.forceTriggerReminderNow())
            refreshDiagnostics()
        }
    }

    fun forceStaleActiveReminder() {
        viewModelScope.launch {
            setDebugOutput(reminderDebugHelper.forceStaleActiveReminder())
            refreshDiagnostics()
        }
    }

    fun forceHardTimeoutScenario() {
        viewModelScope.launch {
            setDebugOutput(reminderDebugHelper.forceHardTimeoutScenario())
            refreshDiagnostics()
        }
    }

    fun forceSyncNow() {
        setDebugOutput(reminderDebugHelper.forceSyncNow())
        viewModelScope.launch {
            refreshDiagnostics()
        }
    }

    fun dumpCurrentReminderState() {
        setDebugOutput(reminderDebugHelper.dumpState())
    }

    fun dumpCaregiverPermissionSummary() {
        viewModelScope.launch {
            setDebugOutput(reminderDebugHelper.dumpCaregiverPermissionSummary())
            refreshDiagnostics()
        }
    }

    fun dumpCurrentLinkState() {
        viewModelScope.launch {
            setDebugOutput(reminderDebugHelper.dumpCurrentLinkState())
            refreshDiagnostics()
        }
    }

    fun debugGenerateInviteCode() {
        viewModelScope.launch {
            setDebugOutput(reminderDebugHelper.debugGenerateInviteCode())
            refreshDiagnostics()
        }
    }

    fun dumpRemoteMedications() {
        viewModelScope.launch {
            setDebugOutput(reminderDebugHelper.dumpRemoteMedicationSummary())
            refreshDiagnostics()
        }
    }

    fun dumpLastRestoreResult() {
        setDebugOutput(reminderDebugHelper.dumpLastRestoreResult())
        viewModelScope.launch {
            refreshDiagnostics()
        }
    }

    fun dumpSavedMedicationSchedules() {
        viewModelScope.launch {
            setDebugOutput(reminderDebugHelper.dumpSavedMedicationSchedules())
            refreshDiagnostics()
        }
    }

    fun dumpLocalMedications() {
        viewModelScope.launch {
            setDebugOutput(reminderDebugHelper.dumpLocalMedicationSummary())
            refreshDiagnostics()
        }
    }

    fun forceReconcileRemoteMedications() {
        viewModelScope.launch {
            setDebugOutput(reminderDebugHelper.forceReconcileRemoteMedications())
            refreshDiagnostics()
        }
    }

    fun clearDebugActionMessage() {
        _debugActionMessage.value = null
    }

    fun clearUiMessage() {
        _uiMessage.value = null
    }

    fun dismissDebugReportDialog() {
        _showDebugReportDialog.value = false
    }

    private fun setDebugOutput(message: String) {
        _debugActionMessage.value = message
        _debugReport.value = message
        _showDebugReportDialog.value = message.isNotBlank()
    }

    fun openReliabilityHelp() {
        _debugActionMessage.value = deviceReliabilitySettingsHelper.openBestSettings(_startupDiagnostics.value)
    }

    fun refreshDiagnostics() {
        viewModelScope.launch {
            _startupDiagnostics.value = appStartupValidator.collectDiagnostics()
            _debugDiagnostics.value = appDiagnosticsHelper.loadSnapshot()
            _reliabilityHelp.value = deviceReliabilitySettingsHelper.buildUiState(_startupDiagnostics.value)
        }
    }
}
