package com.routinemed.app.safety

import com.routinemed.app.data.remote.AuthService
import com.routinemed.app.data.remote.FirestoreService
import com.routinemed.app.data.remote.models.AuditEntry
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuditedMutationExecutor @Inject constructor(
    private val authService: AuthService,
    private val firestoreService: FirestoreService,
    private val appDiagnosticsLogger: AppDiagnosticsLogger
) {
    companion object {
        private const val TAG = "AuditedMutation"
    }

    suspend fun <T> execute(
        targetPatientId: String,
        actionType: String,
        targetEntityId: (T) -> String,
        summary: (T) -> String,
        actorRoleOverride: String? = null,
        auditFailureIsFatal: Boolean = true,
        mutation: suspend () -> T
    ): T {
        val actorUserId = authService.userId
            ?: throw IllegalStateException("A signed-in user is required for audited mutations.")
        val actorRole = actorRoleOverride ?: resolveActorRole(actorUserId)

        val result = mutation()
        try {
            val auditEntry = firestoreService.appendAuditEntryOrThrow(
                patientId = targetPatientId,
                entry = AuditEntry(
                    timestamp = System.currentTimeMillis(),
                    actorUserId = actorUserId,
                    actorRole = actorRole,
                    targetPatientId = targetPatientId,
                    actionType = actionType,
                    targetEntityId = targetEntityId(result),
                    summary = summary(result)
                )
            )
            appDiagnosticsLogger.logInfo(
                TAG,
                "Audit write succeeded",
                extras = mapOf(
                    "targetPatientId" to targetPatientId,
                    "actionType" to actionType,
                    "targetEntityId" to targetEntityId(result),
                    "auditId" to auditEntry.auditId
                )
            )
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(
                TAG,
                "Mutation completed but audit append failed",
                e,
                extras = mapOf(
                    "targetPatientId" to targetPatientId,
                    "actionType" to actionType,
                    "targetEntityId" to targetEntityId(result)
                )
            )
            if (auditFailureIsFatal) {
                throw IllegalStateException("The change was made but could not be fully recorded.", e)
            }
        }

        return result
    }

    private suspend fun resolveActorRole(actorUserId: String): String {
        val userDoc = authService.fetchUserDocument(actorUserId)
        val roles = userDoc?.roles.orEmpty()
        return roles.joinToString("/").ifBlank { "PATIENT" }
    }
}
