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
import com.routinemed.app.data.repository.MedicationRepository
import com.routinemed.app.domain.usecases.DeleteMedicationUseCase
import com.routinemed.app.domain.usecases.UpdateMedicationUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import org.json.JSONArray
import javax.inject.Inject

/** Saves/restores a RoutineType Set by joining names with commas. */
private val EditRoutineTypeSetSaver = Saver<Set<RoutineType>, String>(
    save    = { types -> types.joinToString(",") { it.name } },
    restore = { str ->
        if (str.isBlank()) setOf(RoutineType.BREAKFAST)
        else str.split(",").mapNotNull { runCatching { RoutineType.valueOf(it.trim()) }.getOrNull() }.toSet()
    }
)

@OptIn(SavedStateHandleSaveableApi::class)
@HiltViewModel
class EditMedicationViewModel @Inject constructor(
    private val medicationRepository: MedicationRepository,
    private val updateMedicationUseCase: UpdateMedicationUseCase,
    private val deleteMedicationUseCase: DeleteMedicationUseCase,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    private companion object {
        private const val KEY_EDIT_STATE_MEDICATION_ID = "edit_state_medication_id"
    }

    private val medicationId: Long = savedStateHandle.get<Long>("medicationId") ?: 0L

    // ── Form fields (all SavedStateHandle-backed) ─────────────────────────────

    var medicationName  by savedStateHandle.saveable { mutableStateOf("") }
    var dose            by savedStateHandle.saveable { mutableStateOf("") }
    var notes           by savedStateHandle.saveable { mutableStateOf("") }
    var selectedRoutines by savedStateHandle.saveable(stateSaver = EditRoutineTypeSetSaver) {
        mutableStateOf(setOf(RoutineType.BREAKFAST))
    }
    var customTimesJson by savedStateHandle.saveable { mutableStateOf("") }

    // photoPath: manual property because savedStateHandle.saveable requires non-nullable T
    private val _photoPath = mutableStateOf<String?>(savedStateHandle.get<String>("edit_photo"))
    var photoPath: String?
        get() = _photoPath.value
        set(value) {
            _photoPath.value = value
            if (value != null) savedStateHandle["edit_photo"] = value
            else savedStateHandle.remove<String>("edit_photo")
        }

    // Transient UI state
    var isLoading    by mutableStateOf(false)
    var saveSuccess  by mutableStateOf(false)
    var errorMessage by mutableStateOf<String?>(null)
    var isLoaded     by mutableStateOf(false)

    // Original medication (needed to pass all unchanged fields through on save)
    private var originalMedication: Medication? = null

    init {
        loadMedication()
    }

    private fun loadMedication() {
        viewModelScope.launch {
            val med = medicationRepository.getMedicationById(medicationId)
            if (med != null) {
                originalMedication = med
                if (savedStateHandle.get<Long>(KEY_EDIT_STATE_MEDICATION_ID) != medicationId) {
                    medicationName = med.name
                    dose = med.dose
                    notes = med.notes
                    photoPath = med.photoPath
                    selectedRoutines = med.selectedRoutineTypes().toSet()
                    customTimesJson = med.customTimesJson
                    savedStateHandle[KEY_EDIT_STATE_MEDICATION_ID] = medicationId
                }
            }
            isLoaded = true
        }
    }

    // ── Routine/time helpers (same logic as AddMedicationViewModel) ───────────

    fun toggleRoutine(routineType: RoutineType) {
        selectedRoutines = if (routineType in selectedRoutines) {
            if (selectedRoutines.size > 1) selectedRoutines - routineType else selectedRoutines
        } else {
            selectedRoutines + routineType
        }
        if (RoutineType.CUSTOM !in selectedRoutines) customTimesJson = ""
    }

    fun customTimesList(): List<Pair<Int, Int>> {
        if (customTimesJson.isBlank()) return emptyList()
        return customTimesJson.split(",").mapNotNull { token ->
            val parts = token.trim().split(":")
            if (parts.size == 2) runCatching { Pair(parts[0].toInt(), parts[1].toInt()) }.getOrNull()
            else null
        }
    }

    fun addCustomTime(hour: Int, minute: Int) {
        val times = customTimesList().toMutableList()
        if (times.size >= 4) return
        times.add(Pair(hour, minute))
        times.sortWith(compareBy({ it.first }, { it.second }))
        customTimesJson = times.joinToString(",") { "%02d:%02d".format(it.first, it.second) }
    }

    fun removeCustomTime(index: Int) {
        val times = customTimesList().toMutableList()
        if (index !in times.indices) return
        times.removeAt(index)
        customTimesJson = times.joinToString(",") { "%02d:%02d".format(it.first, it.second) }
    }

    fun canSave(): Boolean =
        medicationName.isNotBlank() && dose.isNotBlank() &&
        selectedRoutines.isNotEmpty() &&
        (RoutineType.CUSTOM !in selectedRoutines || customTimesList().isNotEmpty())

    // ── Save ─────────────────────────────────────────────────────────────────

    fun saveChanges() {
        if (!canSave()) {
            errorMessage = "Please fill in the medication name, dose, and select at least one routine."
            return
        }

        val typesJson = JSONArray().apply {
            selectedRoutines.sortedBy { it.ordinal }.forEach { put(it.name) }
        }.toString()
        val primaryRoutine = selectedRoutines.minByOrNull { it.ordinal } ?: RoutineType.BREAKFAST
        val timesJson = if (RoutineType.CUSTOM in selectedRoutines) customTimesJson.trim() else ""

        val orig = originalMedication
        val updated = Medication(
            id               = medicationId,
            name             = medicationName.trim(),
            dose             = dose.trim(),
            routineType      = primaryRoutine,
            notes            = notes.trim(),
            photoPath        = photoPath,
            isActive         = orig?.isActive ?: true,
            createdAt        = orig?.createdAt ?: System.currentTimeMillis(),
            routineTypesJson = typesJson,
            customTimesJson  = timesJson
        )

        viewModelScope.launch {
            isLoading    = true
            errorMessage = null
            try {
                updateMedicationUseCase(updated)
                saveSuccess = true
            } catch (e: Exception) {
                errorMessage = "Could not save changes. Please try again."
            } finally {
                isLoading = false
            }
        }
    }

    fun deleteMedication() {
        viewModelScope.launch {
            isLoading = true
            errorMessage = null
            try {
                val medication = originalMedication
                    ?: medicationRepository.getMedicationById(medicationId)
                    ?: Medication(
                        id = medicationId,
                        name = medicationName.trim(),
                        dose = dose.trim(),
                        routineType = selectedRoutines.minByOrNull { it.ordinal } ?: RoutineType.BREAKFAST,
                        notes = notes.trim(),
                        photoPath = photoPath,
                        isActive = true,
                        createdAt = System.currentTimeMillis(),
                        routineTypesJson = JSONArray().apply {
                            selectedRoutines.sortedBy { it.ordinal }.forEach { put(it.name) }
                        }.toString(),
                        customTimesJson = if (RoutineType.CUSTOM in selectedRoutines) customTimesJson.trim() else ""
                    )
                deleteMedicationUseCase.deleteWholeMedication(medication)
                saveSuccess = true
            } catch (e: Exception) {
                errorMessage = e.message ?: "Could not delete this medication. Please try again."
            } finally {
                isLoading = false
            }
        }
    }
}
