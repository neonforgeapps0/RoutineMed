package com.routinemed.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.routinemed.app.data.models.LogEntry
import com.routinemed.app.data.models.LogStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface LogEntryDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(logEntry: LogEntry): Long

    @Query("SELECT * FROM log_entries WHERE medicationId = :medicationId ORDER BY timestamp DESC")
    fun getLogsForMedication(medicationId: Long): Flow<List<LogEntry>>

    @Query("""
        SELECT * FROM log_entries
        WHERE timestamp >= :startOfDay AND timestamp <= :endOfDay
        ORDER BY timestamp ASC
    """)
    fun getLogsForDay(startOfDay: Long, endOfDay: Long): Flow<List<LogEntry>>

    @Query("""
        SELECT * FROM log_entries
        WHERE timestamp >= :startOfDay AND timestamp <= :endOfDay
    """)
    suspend fun getLogsForDayOnce(startOfDay: Long, endOfDay: Long): List<LogEntry>

    @Query("""
        SELECT * FROM log_entries
        WHERE medicationId = :medicationId
        AND timestamp >= :startOfDay AND timestamp <= :endOfDay
        LIMIT 1
    """)
    suspend fun getLogForMedicationToday(
        medicationId: Long,
        startOfDay: Long,
        endOfDay: Long
    ): LogEntry?

    @Query("SELECT COUNT(*) FROM log_entries WHERE status = :status AND timestamp >= :since")
    suspend fun countByStatusSince(status: LogStatus, since: Long): Int

    @Query("SELECT COUNT(*) FROM log_entries WHERE medicationId = :medicationId AND status = :status AND timestamp >= :since")
    suspend fun countByMedicationAndStatusSince(medicationId: Long, status: LogStatus, since: Long): Int

    @Query("SELECT * FROM log_entries ORDER BY timestamp DESC LIMIT 50")
    fun getRecentLogs(): Flow<List<LogEntry>>

    @Query("SELECT * FROM log_entries ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentLogsOnce(limit: Int): List<LogEntry>

    // All logs since a given timestamp — used for weekly stats and streak calculation
    @Query("SELECT * FROM log_entries WHERE timestamp >= :since ORDER BY timestamp ASC")
    fun getLogsSince(since: Long): Flow<List<LogEntry>>

    @Query("SELECT * FROM log_entries WHERE timestamp >= :since ORDER BY timestamp ASC")
    suspend fun getLogsSinceOnce(since: Long): List<LogEntry>
}
