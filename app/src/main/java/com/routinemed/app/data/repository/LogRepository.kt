package com.routinemed.app.data.repository

import com.routinemed.app.data.local.LogEntryDao
import com.routinemed.app.data.models.LogEntry
import com.routinemed.app.data.models.LogStatus
import kotlinx.coroutines.flow.Flow
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LogRepository @Inject constructor(
    private val logEntryDao: LogEntryDao
) {
    suspend fun addLog(logEntry: LogEntry): Long =
        logEntryDao.insert(logEntry)

    fun getLogsForMedication(medicationId: Long): Flow<List<LogEntry>> =
        logEntryDao.getLogsForMedication(medicationId)

    fun getLogsForToday(): Flow<List<LogEntry>> {
        val (start, end) = getTodayRange()
        return logEntryDao.getLogsForDay(start, end)
    }

    suspend fun getTodayLogsOnce(): List<LogEntry> {
        val (start, end) = getTodayRange()
        return logEntryDao.getLogsForDayOnce(start, end)
    }

    suspend fun getTodayLogForMedication(medicationId: Long): LogEntry? {
        val (start, end) = getTodayRange()
        return logEntryDao.getLogForMedicationToday(medicationId, start, end)
    }

    fun getRecentLogs(): Flow<List<LogEntry>> =
        logEntryDao.getRecentLogs()

    suspend fun getRecentLogsOnce(limit: Int = 50): List<LogEntry> =
        logEntryDao.getRecentLogsOnce(limit)

    /** Reactive stream of all log entries from the past 30 days — used for stats. */
    fun getLogsForPast30Days(): Flow<List<LogEntry>> {
        val since = System.currentTimeMillis() - (30L * 24 * 60 * 60 * 1000)
        return logEntryDao.getLogsSince(since)
    }

    /**
     * Counts how many SNOOZED logs exist for [medicationId] since midnight today.
     * Used by SnoozeReceiver to decide when to escalate to MISSED.
     */
    suspend fun countTodaySnoozesForMedication(medicationId: Long): Int {
        val (start, _) = getTodayRange()
        return logEntryDao.countByMedicationAndStatusSince(medicationId, LogStatus.SNOOZED, start)
    }

    suspend fun countTakenThisWeek(): Int {
        val since = System.currentTimeMillis() - (7 * 24 * 60 * 60 * 1000L)
        return logEntryDao.countByStatusSince(LogStatus.TAKEN, since)
    }

    suspend fun countMissedThisWeek(): Int {
        val since = System.currentTimeMillis() - (7 * 24 * 60 * 60 * 1000L)
        return logEntryDao.countByStatusSince(LogStatus.MISSED, since)
    }

    /** Count consecutive days (ending today) that have at least one TAKEN log. */
    suspend fun getCurrentStreak(): Int {
        val msPerDay = 24L * 60 * 60 * 1000
        val since = System.currentTimeMillis() - (30L * msPerDay)
        val logs = logEntryDao.getLogsSinceOnce(since)

        if (logs.none { it.status == LogStatus.TAKEN }) return 0

        var streak = 0
        var dayStart = startOfDay(System.currentTimeMillis())
        var foundAnyTaken = false

        repeat(30) {
            val dayEnd = dayStart + msPerDay - 1
            val hasTaken = logs.any {
                it.timestamp in dayStart..dayEnd && it.status == LogStatus.TAKEN
            }
            if (hasTaken) {
                streak++
                foundAnyTaken = true
            } else if (foundAnyTaken) {
                // A gap — streak is broken
                return streak
            }
            // If daysBack == 0 and no taken yet, skip (today may be in progress)
            dayStart -= msPerDay
        }
        return streak
    }

    private fun startOfDay(timestamp: Long): Long {
        return Calendar.getInstance().apply {
            timeInMillis = timestamp
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun getTodayRange(): Pair<Long, Long> {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val start = cal.timeInMillis
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        val end = cal.timeInMillis
        return Pair(start, end)
    }
}
