package com.routinemed.app.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.routinemed.app.data.models.LogEntry
import com.routinemed.app.data.models.LogStatus
import com.routinemed.app.data.repository.LogRepository
import com.routinemed.app.domain.usecases.DeleteMedicationUseCase
import com.routinemed.app.domain.usecases.GetTodayScheduleUseCase
import com.routinemed.app.domain.usecases.LogMedicationActionUseCase
import com.routinemed.app.domain.usecases.ScheduledMedication
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

data class WeeklyStats(val adherencePercent: Int, val streak: Int)
data class LogResult(val medicationName: String, val streak: Int)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val getTodayScheduleUseCase: GetTodayScheduleUseCase,
    private val deleteMedicationUseCase: DeleteMedicationUseCase,
    private val logMedicationActionUseCase: LogMedicationActionUseCase,
    private val logRepository: LogRepository
) : ViewModel() {
    companion object {
        private const val TAG = "HomeDelete"
    }

    val todaySchedule: StateFlow<List<ScheduledMedication>> =
        getTodayScheduleUseCase()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val nextMedication: StateFlow<ScheduledMedication?> =
        todaySchedule
            .map { it.firstOrNull { s -> s.todayLog == null || s.todayLog.status == LogStatus.SNOOZED } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val weeklyStats: StateFlow<WeeklyStats> =
        logRepository.getLogsForPast30Days()
            .map { logs -> computeStats(logs) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeeklyStats(100, 0))

    private val _logResult = MutableSharedFlow<LogResult>()
    val logResult = _logResult.asSharedFlow()

    fun markNextAsTaken() {
        viewModelScope.launch {
            val next = nextMedication.value ?: return@launch
            logMedicationActionUseCase(
                next.medication.id,
                next.activeRoutineType,
                LogStatus.TAKEN,
                next.slotKey
            )
            val streak = logRepository.getCurrentStreak()
            _logResult.emit(LogResult(next.medication.name, streak))
        }
    }

    fun markTaken(scheduled: ScheduledMedication) {
        viewModelScope.launch {
            logMedicationActionUseCase(
                scheduled.medication.id,
                scheduled.activeRoutineType,
                LogStatus.TAKEN,
                scheduled.slotKey
            )
            val streak = logRepository.getCurrentStreak()
            _logResult.emit(LogResult(scheduled.medication.name, streak))
        }
    }

    fun deleteMedication(scheduled: ScheduledMedication) {
        Log.d(
            TAG,
            "deleteMedication requested: id=${scheduled.medication.id}, name=${scheduled.medication.name}, routine=${scheduled.activeRoutineType.name}"
        )
        viewModelScope.launch {
            deleteMedicationUseCase(scheduled)
        }
    }

    private fun computeStats(logs: List<LogEntry>): WeeklyStats {
        val weekAgo = System.currentTimeMillis() - (7L * 24 * 60 * 60 * 1000)
        val weekLogs = logs.filter { it.timestamp >= weekAgo }
        val taken = weekLogs.count { it.status == LogStatus.TAKEN }
        val total = weekLogs.count { it.status == LogStatus.TAKEN || it.status == LogStatus.MISSED }
        val adherence = if (total > 0) (taken * 100 / total) else 100
        return WeeklyStats(adherence, computeStreak(logs))
    }

    private fun computeStreak(logs: List<LogEntry>): Int {
        if (logs.none { it.status == LogStatus.TAKEN }) return 0
        val msPerDay = 24L * 60 * 60 * 1000
        var dayStart = startOfDay(System.currentTimeMillis())
        var streak = 0
        var foundAnyTaken = false
        repeat(30) {
            val dayEnd = dayStart + msPerDay - 1
            val hasTaken = logs.any { it.timestamp in dayStart..dayEnd && it.status == LogStatus.TAKEN }
            if (hasTaken) { streak++; foundAnyTaken = true }
            else if (foundAnyTaken) return streak
            dayStart -= msPerDay
        }
        return streak
    }

    private fun startOfDay(ts: Long) = Calendar.getInstance().apply {
        timeInMillis = ts
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}
