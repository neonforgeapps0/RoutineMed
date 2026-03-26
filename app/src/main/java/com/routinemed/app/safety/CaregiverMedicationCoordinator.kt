package com.routinemed.app.safety

import com.routinemed.app.data.remote.FirestoreService
import com.routinemed.app.data.remote.models.AuditActionType
import com.routinemed.app.data.remote.models.MedicationDocument
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CaregiverMedicationCoordinator @Inject constructor(
    private val firestoreService: FirestoreService,
    private val auditedMutationExecutor: AuditedMutationExecutor
) {
    suspend fun upsertMedication(
        caregiverId: String,
        patientId: String,
        medicationDocument: MedicationDocument
    ): MedicationDocument {
        if (!firestoreService.caregiverCanManageMedications(caregiverId, patientId)) {
            throw IllegalStateException("This caregiver cannot manage medications for this patient.")
        }
        val actionType = if (medicationDocument.medicationId.isBlank()) {
            AuditActionType.MEDICATION_CREATED
        } else {
            AuditActionType.MEDICATION_EDITED
        }
        val summaryPrefix = if (actionType == AuditActionType.MEDICATION_CREATED) "created" else "updated"
        return auditedMutationExecutor.execute(
            targetPatientId = patientId,
            actionType = actionType,
            targetEntityId = { it.medicationId },
            summary = { "Caregiver $summaryPrefix medication '${it.name}'." }
        ) {
            firestoreService.upsertPatientMedication(patientId, medicationDocument).also {
                firestoreService.recountAndStoreActiveMedicationCount(patientId)
            }
        }
    }

    suspend fun deleteMedication(
        caregiverId: String,
        patientId: String,
        medicationId: String,
        medicationName: String
    ) {
        if (!firestoreService.caregiverCanManageMedications(caregiverId, patientId)) {
            throw IllegalStateException("This caregiver cannot manage medications for this patient.")
        }
        auditedMutationExecutor.execute(
            targetPatientId = patientId,
            actionType = AuditActionType.MEDICATION_DELETED,
            targetEntityId = { medicationId },
            summary = { "Caregiver deleted medication '$medicationName'." }
        ) {
            firestoreService.deactivatePatientMedication(patientId, medicationId)
            firestoreService.recountAndStoreActiveMedicationCount(patientId)
            medicationId
        }
    }
}
