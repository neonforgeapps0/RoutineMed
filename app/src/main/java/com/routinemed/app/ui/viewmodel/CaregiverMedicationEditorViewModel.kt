package com.routinemed.app.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.routinemed.app.data.models.RoutineType
import com.routinemed.app.data.remote.AuthService
import com.routinemed.app.data.remote.FirestoreService
import com.routinemed.app.data.remote.models.MedicationDocument
import com.routinemed.app.safety.CaregiverMedicationCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch
import org.json.JSONArray

@HiltViewModel
class CaregiverMedicationEditorViewModel @Inject constructor(
    private val authService: AuthService,
    private val firestoreService: FirestoreService,
    private val caregiverMedicationCoordinator: CaregiverMedicationCoordinator,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    val patientId: String = savedStateHandle["patientId"] ?: ""
    private val medicationIdArg: String = savedStateHandle["medicationId"] ?: "new"
    private val isNewMedication = medicationIdArg == "new"

    var medicationName by mutableStateOf("")
    var dose by mutableStateOf("")
    var notes by mutableStateOf("")
    var selectedRoutines by mutableStateOf(setOf(RoutineType.BREAKFAST))
    var customTimesJson by mutableStateOf("")
    var isLoading by mutableStateOf(false)
    var isLoaded by mutableStateOf(false)
    var errorMessage by mutableStateOf<String?>(null)
    var shouldClose by mutableStateOf(false)
    var existingMedicationName by mutableStateOf("")

    init {
        load()
    }

    private fun load() {
        val caregiverId = authService.userId ?: return
        if (isNewMedication) {
            isLoaded = true
            return
        }
        viewModelScope.launch {
            isLoading = true
            val medication = firestoreService.getPatientMedicationDocument(
                caregiverId = caregiverId,
                patientId = patientId,
                medicationId = medicationIdArg
            )
            if (medication != null) {
                populateFrom(medication)
            } else {
                errorMessage = "Could not load this medication."
            }
            isLoading = false
            isLoaded = true
        }
    }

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
            if (parts.size == 2) runCatching {
                Pair(parts[0].toInt(), parts[1].toInt())
            }.getOrNull() else null
        }
    }

    fun addCustomTime(hour: Int, minute: Int) {
        val times = customTimesList().toMutableList()
        if (times.size >= 4) return
        times += hour to minute
        times.sortWith(compareBy({ it.first }, { it.second }))
        customTimesJson = times.joinToString(",") { "%02d:%02d".format(it.first, it.second) }
    }

    fun removeCustomTime(index: Int) {
        val times = customTimesList().toMutableList()
        if (index !in times.indices) return
        times.removeAt(index)
        customTimesJson = times.joinToString(",") { "%02d:%02d".format(it.first, it.second) }
    }

    fun canSave(): Boolean {
        return medicationName.isNotBlank() &&
            dose.isNotBlank() &&
            selectedRoutines.isNotEmpty() &&
            (RoutineType.CUSTOM !in selectedRoutines || customTimesList().isNotEmpty())
    }

    fun save() {
        val caregiverId = authService.userId ?: return
        if (!canSave()) {
            errorMessage = "Please complete the medication details and routine times."
            return
        }

        val primaryRoutine = selectedRoutines.minByOrNull { it.ordinal } ?: RoutineType.BREAKFAST
        val routineTypesJson = JSONArray().apply {
            selectedRoutines.sortedBy { it.ordinal }.forEach { put(it.name) }
        }.toString()
        val document = MedicationDocument(
            medicationId = if (isNewMedication) "" else medicationIdArg,
            name = medicationName.trim(),
            dose = dose.trim(),
            routineType = primaryRoutine.name,
            notes = notes.trim(),
            isActive = true,
            routineTypesJson = routineTypesJson,
            customTimesJson = if (RoutineType.CUSTOM in selectedRoutines) customTimesJson.trim() else ""
        )

        viewModelScope.launch {
            isLoading = true
            errorMessage = null
            runCatching {
                caregiverMedicationCoordinator.upsertMedication(caregiverId, patientId, document)
            }.onSuccess {
                shouldClose = true
            }.onFailure {
                errorMessage = it.message ?: "Could not save this medication."
            }
            isLoading = false
        }
    }

    fun deleteMedication() {
        val caregiverId = authService.userId ?: return
        if (isNewMedication) return
        viewModelScope.launch {
            isLoading = true
            errorMessage = null
            runCatching {
                caregiverMedicationCoordinator.deleteMedication(
                    caregiverId = caregiverId,
                    patientId = patientId,
                    medicationId = medicationIdArg,
                    medicationName = existingMedicationName.ifBlank { medicationName }
                )
            }.onSuccess {
                shouldClose = true
            }.onFailure {
                errorMessage = it.message ?: "Could not remove this medication."
            }
            isLoading = false
        }
    }

    private fun populateFrom(document: MedicationDocument) {
        medicationName = document.name
        existingMedicationName = document.name
        dose = document.dose
        notes = document.notes
        selectedRoutines = buildSet {
            if (document.routineTypesJson.isBlank()) {
                add(runCatching { RoutineType.valueOf(document.routineType) }.getOrDefault(RoutineType.BREAKFAST))
            } else {
                val array = JSONArray(document.routineTypesJson)
                repeat(array.length()) { index ->
                    add(runCatching { RoutineType.valueOf(array.getString(index)) }.getOrDefault(RoutineType.BREAKFAST))
                }
            }
        }
        customTimesJson = document.customTimesJson
    }
}
