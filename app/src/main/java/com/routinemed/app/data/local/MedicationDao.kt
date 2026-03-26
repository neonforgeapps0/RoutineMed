package com.routinemed.app.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.routinemed.app.data.models.Medication
import com.routinemed.app.data.models.RoutineType
import kotlinx.coroutines.flow.Flow

@Dao
interface MedicationDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(medication: Medication): Long

    @Update
    suspend fun update(medication: Medication)

    @Delete
    suspend fun delete(medication: Medication)

    @Query("SELECT * FROM medications WHERE isActive = 1 ORDER BY routineType ASC")
    fun getAllActive(): Flow<List<Medication>>

    @Query("SELECT * FROM medications WHERE id = :id")
    suspend fun getById(id: Long): Medication?

    @Query("SELECT * FROM medications WHERE routineType = :routineType AND isActive = 1")
    suspend fun getByRoutineType(routineType: RoutineType): List<Medication>

    @Query("UPDATE medications SET isActive = 0 WHERE id = :id")
    suspend fun softDelete(id: Long)

    @Query("SELECT * FROM medications WHERE isActive = 1")
    suspend fun getAllActiveOnce(): List<Medication>

    @Query("SELECT * FROM medications")
    suspend fun getAllOnce(): List<Medication>
}
