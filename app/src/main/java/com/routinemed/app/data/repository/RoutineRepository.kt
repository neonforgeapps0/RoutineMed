package com.routinemed.app.data.repository

import com.routinemed.app.data.local.RoutineDao
import com.routinemed.app.data.models.Routine
import com.routinemed.app.data.models.RoutineType
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoutineRepository @Inject constructor(
    private val routineDao: RoutineDao
) {
    fun getAllRoutines(): Flow<List<Routine>> =
        routineDao.getAll()

    suspend fun getRoutineByType(type: RoutineType): Routine? =
        routineDao.getByType(type)

    suspend fun updateRoutine(routine: Routine) =
        routineDao.update(routine)

    suspend fun getAllEnabledRoutines(): List<Routine> =
        routineDao.getAllEnabled()
}
