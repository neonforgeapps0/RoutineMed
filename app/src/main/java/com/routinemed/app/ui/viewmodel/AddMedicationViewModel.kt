package com.routinemed.app.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.SavedStateHandleSaveableApi
import androidx.lifecycle.viewmodel.compose.saveable
import com.routinemed.app.data.models.Medication
import com.routinemed.app.data.models.RoutineType
import com.routinemed.app.data.preferences.UserPreferences
import com.routinemed.app.domain.usecases.AddMedicationUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import javax.inject.Inject

/** Saves/restores a RoutineType Set by joining names with commas. */
private val RoutineTypeSetSaver = Saver<Set<RoutineType>, String>(
    save    = { types -> types.joinToString(",") { it.name } },
    restore = { str ->
        if (str.isBlank()) setOf(RoutineType.BREAKFAST)
        else str.split(",").mapNotNull { runCatching { RoutineType.valueOf(it.trim()) }.getOrNull() }.toSet()
    }
)

@OptIn(SavedStateHandleSaveableApi::class)
@HiltViewModel
class AddMedicationViewModel @Inject constructor(
    private val addMedicationUseCase: AddMedicationUseCase,
    private val userPreferences: UserPreferences,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    // ── All form fields backed by SavedStateHandle so they survive process death ──

    private var _currentStep by savedStateHandle.saveable { mutableStateOf(0) }
    val currentStep: Int get() = _currentStep

    var medicationName by savedStateHandle.saveable { mutableStateOf("") }
    var dose           by savedStateHandle.saveable { mutableStateOf("") }
    var notes          by savedStateHandle.saveable { mutableStateOf("") }

    /** Set of all selected routine types (multi-select). Defaults to BREAKFAST. */
    var selectedRoutines by savedStateHandle.saveable(stateSaver = RoutineTypeSetSaver) {
        mutableStateOf(setOf(RoutineType.BREAKFAST))
    }

    /** Custom times stored as comma-separated "HH:MM" strings, e.g. "08:30,13:00".
     *  Only relevant when [RoutineType.CUSTOM] is in [selectedRoutines]. */
    var customTimesJson by savedStateHandle.saveable { mutableStateOf("") }

    // savedStateHandle.saveable requires T : Any (non-nullable), so photoPath
    // is managed manually: mutableStateOf drives Compose recomposition,
    // savedStateHandle drives persistence across process death.
    private val _photoPath = mutableStateOf<String?>(savedStateHandle.get<String>("photo"))
    var photoPath: String?
        get() = _photoPath.value
        set(value) {
            _photoPath.value = value
            if (value != null) savedStateHandle["photo"] = value
            else savedStateHandle.remove<String>("photo")
        }

    // Transient UI state — these don't need persistence
    var saveSuccess  by mutableStateOf(false)
    var isLoading    by mutableStateOf(false)
    var errorMessage by mutableStateOf<String?>(null)
    var showKeepAppOpenGuidance by mutableStateOf(false)

    val totalSteps = 3

    fun nextStep() {
        if (canAdvance() && _currentStep < totalSteps - 1) _currentStep++
    }

    fun previousStep() {
        if (_currentStep > 0) _currentStep--
    }

    fun canAdvance(): Boolean = when (_currentStep) {
        0    -> medicationName.isNotBlank() && dose.isNotBlank()
        1    -> selectedRoutines.isNotEmpty() &&
                (RoutineType.CUSTOM !in selectedRoutines || customTimesList().isNotEmpty())
        else -> true
    }

    // ── Routine selection helpers ─────────────────────────────────────────────

    fun toggleRoutine(routineType: RoutineType) {
        selectedRoutines = if (routineType in selectedRoutines) {
            // Prevent deselecting the last item
            if (selectedRoutines.size > 1) selectedRoutines - routineType
            else selectedRoutines
        } else {
            selectedRoutines + routineType
        }
        // Clear custom times if CUSTOM was just deselected
        if (RoutineType.CUSTOM !in selectedRoutines) customTimesJson = ""
    }

    // ── Custom time helpers ───────────────────────────────────────────────────

    fun customTimesList(): List<Pair<Int, Int>> {
        if (customTimesJson.isBlank()) return emptyList()
        return customTimesJson.split(",").mapNotNull { token ->
            val parts = token.trim().split(":")
            if (parts.size == 2) runCatching {
                Pair(parts[0].toInt(), parts[1].toInt())
            }.getOrNull() else null
        }
    }

    fun addCustomTime(hour: Int, minute: Int) {
        val times = customTimesList().toMutableList()
        if (times.size >= 4) return
        times.add(Pair(hour, minute))
        // Sort chronologically
        times.sortWith(compareBy({ it.first }, { it.second }))
        customTimesJson = times.joinToString(",") { "%02d:%02d".format(it.first, it.second) }
    }

    fun removeCustomTime(index: Int) {
        val times = customTimesList().toMutableList()
        if (index !in times.indices) return
        times.removeAt(index)
        customTimesJson = times.joinToString(",") { "%02d:%02d".format(it.first, it.second) }
    }

    // ── Save ─────────────────────────────────────────────────────────────────

    fun saveMedication() {
        if (medicationName.isBlank() || dose.isBlank()) {
            errorMessage = "Please fill in the medication name and dose."
            return
        }
        if (selectedRoutines.isEmpty()) {
            errorMessage = "Please select at least one routine."
            return
        }
        if (RoutineType.CUSTOM in selectedRoutines && customTimesList().isEmpty()) {
            errorMessage = "Please add at least one custom time."
            return
        }

        val typesJson = JSONArray().apply {
            selectedRoutines.sortedBy { it.ordinal }.forEach { put(it.name) }
        }.toString()

        val primaryRoutine = selectedRoutines.minByOrNull { it.ordinal } ?: RoutineType.BREAKFAST
        val timesJson = if (RoutineType.CUSTOM in selectedRoutines) customTimesJson.trim() else ""

        viewModelScope.launch {
            isLoading    = true
            errorMessage = null
            try {
                addMedicationUseCase(
                    Medication(
                        name             = medicationName.trim(),
                        dose             = dose.trim(),
                        routineType      = primaryRoutine,
                        notes            = notes.trim(),
                        photoPath        = photoPath,
                        routineTypesJson = typesJson,
                        customTimesJson  = timesJson
                    )
                )
                if (!userPreferences.recentsGuidanceShown.first()) {
                    showKeepAppOpenGuidance = true
                    userPreferences.setRecentsGuidanceShown(true)
                }
                saveSuccess = true
            } catch (e: Exception) {
                errorMessage = "Could not save medication. Please try again."
            } finally {
                isLoading = false
            }
        }
    }

    fun dismissKeepAppOpenGuidance() {
        showKeepAppOpenGuidance = false
    }

    fun reset() {
        _currentStep     = 0
        medicationName   = ""
        dose             = ""
        selectedRoutines = setOf(RoutineType.BREAKFAST)
        customTimesJson  = ""
        notes            = ""
        photoPath        = null
        saveSuccess      = false
        showKeepAppOpenGuidance = false
        errorMessage     = null
    }
}
