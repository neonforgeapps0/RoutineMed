package com.routinemed.app.safety

import com.routinemed.app.data.remote.FirestoreService
import com.routinemed.app.data.remote.models.AuditActionType
import com.routinemed.app.data.remote.models.CaregiverPermission
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CaregiverAccessCoordinator @Inject constructor(
    private val firestoreService: FirestoreService,
    private val auditedMutationExecutor: AuditedMutationExecutor
) {
    suspend fun linkCaregiverToPatient(
        caregiverId: String,
        patientId: String,
        permission: CaregiverPermission
    ) {
        auditedMutationExecutor.execute(
            targetPatientId = patientId,
            actionType = AuditActionType.CAREGIVER_LINK_CREATED,
            targetEntityId = { caregiverId },
            summary = { "Caregiver link created with ${permission.label} permission." },
            actorRoleOverride = "CAREGIVER",
            auditFailureIsFatal = false
        ) {
            firestoreService.linkCaregiverToPatient(caregiverId, patientId, permission)
        }
    }

    suspend fun updateCaregiverPermission(
        patientId: String,
        caregiverId: String,
        permission: CaregiverPermission
    ) {
        auditedMutationExecutor.execute(
            targetPatientId = patientId,
            actionType = AuditActionType.CAREGIVER_PERMISSION_CHANGED,
            targetEntityId = { caregiverId },
            summary = { "Caregiver permission changed to ${permission.label}." }
        ) {
            firestoreService.updateCaregiverPermission(patientId, caregiverId, permission)
        }
    }

    suspend fun removeCaregiverLink(patientId: String, caregiverId: String) {
        auditedMutationExecutor.execute(
            targetPatientId = patientId,
            actionType = AuditActionType.CAREGIVER_LINK_REMOVED,
            targetEntityId = { caregiverId },
            summary = { "Caregiver link removed." }
        ) {
            firestoreService.removeCaregiverLink(patientId, caregiverId)
        }
    }
}
