package com.routinemed.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.routinemed.app.data.models.LogEntry
import com.routinemed.app.data.repository.LogRepository
import com.routinemed.app.data.repository.MedicationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class HistoryEntry(val log: LogEntry, val medicationName: String)

@HiltViewModel
class HistoryViewModel @Inject constructor(
    logRepository: LogRepository,
    medicationRepository: MedicationRepository
) : ViewModel() {

    val historyEntries: StateFlow<List<HistoryEntry>> = combine(
        logRepository.getLogsForPast30Days(),
        medicationRepository.getAllActiveMedications()
    ) { logs, medications ->
        val medMap = medications.associateBy { it.id }
        logs.sortedByDescending { it.timestamp }
            .map { log -> HistoryEntry(log, medMap[log.medicationId]?.name ?: "Medication") }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}
