package com.routinemed.app.data.remote.models

data class AuditEntry(
    val auditId: String = "",
    val timestamp: Long = 0L,
    val actorUserId: String = "",
    val actorRole: String = "",
    val targetPatientId: String = "",
    val actionType: String = "",
    val targetEntityId: String = "",
    val summary: String = ""
)

object AuditActionType {
    const val MEDICATION_CREATED = "MEDICATION_CREATED"
    const val MEDICATION_EDITED = "MEDICATION_EDITED"
    const val MEDICATION_DELETED = "MEDICATION_DELETED"
    const val ROUTINE_CHANGED = "ROUTINE_CHANGED"
    const val CAREGIVER_LINK_CREATED = "CAREGIVER_LINK_CREATED"
    const val CAREGIVER_LINK_REMOVED = "CAREGIVER_LINK_REMOVED"
    const val CAREGIVER_PERMISSION_CHANGED = "CAREGIVER_PERMISSION_CHANGED"
    const val RESTORE_COMPLETED = "RESTORE_COMPLETED"
    const val RESTORE_PARTIAL = "RESTORE_PARTIAL"
}
