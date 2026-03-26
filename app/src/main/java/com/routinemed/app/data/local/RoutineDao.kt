package com.routinemed.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.routinemed.app.data.models.Routine
import com.routinemed.app.data.models.RoutineType
import kotlinx.coroutines.flow.Flow

@Dao
interface RoutineDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(routine: Routine)

    @Update
    suspend fun update(routine: Routine)

    @Query("SELECT * FROM routines")
    fun getAll(): Flow<List<Routine>>

    @Query("SELECT * FROM routines WHERE type = :type")
    suspend fun getByType(type: RoutineType): Routine?

    @Query("SELECT * FROM routines WHERE isEnabled = 1")
    suspend fun getAllEnabled(): List<Routine>
}
