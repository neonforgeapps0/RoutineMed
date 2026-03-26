package com.routinemed.app.domain.usecases

import com.routinemed.app.data.models.Medication
import com.routinemed.app.data.repository.MedicationRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetMedicationsUseCase @Inject constructor(
    private val medicationRepository: MedicationRepository
) {
    operator fun invoke(): Flow<List<Medication>> =
        medicationRepository.getAllActiveMedications()
}
