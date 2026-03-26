package com.routinemed.app.data.repository

import com.routinemed.app.data.local.MedicationDao
import com.routinemed.app.data.models.Medication
import com.routinemed.app.data.models.RoutineType
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MedicationRepository @Inject constructor(
    private val medicationDao: MedicationDao
) {
    fun getAllActiveMedications(): Flow<List<Medication>> =
        medicationDao.getAllActive()

    suspend fun getMedicationById(id: Long): Medication? =
        medicationDao.getById(id)

    suspend fun getMedicationsByRoutine(routineType: RoutineType): List<Medication> =
        medicationDao.getByRoutineType(routineType)

    suspend fun addMedication(medication: Medication): Long =
        medicationDao.insert(medication)

    suspend fun upsertMedication(medication: Medication): Long =
        medicationDao.insert(medication)

    suspend fun updateMedication(medication: Medication) =
        medicationDao.update(medication)

    suspend fun deleteMedication(medication: Medication) =
        medicationDao.softDelete(medication.id)

    suspend fun getAllActiveMedicationsOnce(): List<Medication> =
        medicationDao.getAllActiveOnce()

    suspend fun getAllMedicationsOnce(): List<Medication> =
        medicationDao.getAllOnce()
}
