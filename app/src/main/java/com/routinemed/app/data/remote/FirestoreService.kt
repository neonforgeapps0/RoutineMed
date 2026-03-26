package com.routinemed.app.data.remote

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.routinemed.app.data.models.LogEntry
import com.routinemed.app.data.models.Medication
import com.routinemed.app.data.remote.models.AuditEntry
import com.routinemed.app.data.remote.models.CaregiverPermission
import com.routinemed.app.data.remote.models.ConversationDocument
import com.routinemed.app.data.remote.models.InviteCodeDocument
import com.routinemed.app.data.remote.models.LogDocument
import com.routinemed.app.data.remote.models.MedicationDocument
import com.routinemed.app.data.remote.models.MessageDocument
import com.routinemed.app.data.remote.models.UserDocument
import com.routinemed.app.data.remote.models.UserPrivateDocument
import com.routinemed.app.safety.AppDiagnosticsLogger
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlin.random.Random
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FirestoreService @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val appDiagnosticsLogger: AppDiagnosticsLogger
) {
    companion object {
        private const val TAG = "FirestoreService"
    }

    data class InviteCodeCreateResult(
        val code: String? = null,
        val errorDetail: String? = null
    )

    /**
     * Collection layout:
     * - users/{userId}                         safe caregiver-readable profile and linkage data
     * - user_private/{userId}                  patient-only account/device fields
     * - invite_codes/{code}                    invite resolution mapping
     * - medications/{patientId}/items/{medicationId}
     * - logs/{patientId}/entries/{logId}
     * - audit/{patientId}/entries/{auditId}
     * - users/{caregiverId}/pendingAlerts/{alertId}
     * - conversations/{conversationId}
     * - messages/{conversationId}/items/{messageId}
     */

    suspend fun getUser(userId: String): UserDocument? = try {
        val snapshot = firestore.collection("users").document(userId).get().await()
        snapshot.toObject(UserDocument::class.java)?.withResolvedId(snapshot.id)
    } catch (e: Exception) {
        appDiagnosticsLogger.logFailure(TAG, "Could not load user", e, mapOf("userId" to userId))
        null
    }

    suspend fun getUserPrivate(userId: String): UserPrivateDocument? {
        return try {
            val privateSnap = firestore.collection("user_private").document(userId).get().await()
            if (privateSnap.exists()) {
                privateSnap.toObject(UserPrivateDocument::class.java)
            } else {
                migrateLegacyPrivateUserData(userId)
            }
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(TAG, "Could not load private user document", e, mapOf("userId" to userId))
            null
        }
    }

    suspend fun updateUser(doc: UserDocument) {
        try {
            firestore.collection("users").document(doc.userId).set(doc).await()
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(TAG, "Could not update user", e, mapOf("userId" to doc.userId))
        }
    }

    suspend fun updateActiveMedicationCount(userId: String, count: Int) {
        try {
            firestore.collection("users").document(userId)
                .set(
                    mapOf("activeMedicationCount" to count),
                    SetOptions.merge()
                )
                .await()
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(
                TAG,
                "Could not update active medication count",
                e,
                mapOf("userId" to userId, "count" to count)
            )
        }
    }

    suspend fun recountAndStoreActiveMedicationCount(userId: String): Int {
        val count = getAllMedicationDocuments(userId).count { it.isActive }
        updateActiveMedicationCount(userId, count)
        return count
    }

    suspend fun resolveCanonicalRoles(userId: String): Set<String> {
        val doc = getUser(userId) ?: return setOf("PATIENT")
        return buildSet {
            addAll(doc.roles.filter { it.isNotBlank() })
            if (doc.linkedPatients.isNotEmpty()) add("CAREGIVER")
            if (doc.linkedCaregivers.isNotEmpty()) add("PATIENT")
            if (isEmpty()) add("PATIENT")
        }
    }

    suspend fun healUserRolesIfNeeded(userId: String): Set<String> {
        val current = getUser(userId) ?: return setOf("PATIENT")
        val canonicalRoles = resolveCanonicalRoles(userId)
        if (current.roles.toSet() == canonicalRoles) {
            return canonicalRoles
        }

        val healed = current.copy(roles = canonicalRoles.toList().sorted())
        firestore.collection("users").document(userId).set(healed).await()
        appDiagnosticsLogger.logInfo(
            TAG,
            "Healed mismatched user roles from link state",
            mapOf(
                "userId" to userId,
                "oldRoles" to current.roles.joinToString(),
                "newRoles" to healed.roles.joinToString(),
                "linkedPatients" to current.linkedPatients.size,
                "linkedCaregivers" to current.linkedCaregivers.size
            )
        )
        return healed.roles.toSet()
    }

    suspend fun updateUserPrivate(doc: UserPrivateDocument) {
        try {
            firestore.collection("user_private").document(doc.userId).set(doc, SetOptions.merge()).await()
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(TAG, "Could not update private user document", e, mapOf("userId" to doc.userId))
        }
    }

    suspend fun setPendingLinkInviteCode(userId: String, code: String) {
        try {
            firestore.collection("user_private").document(userId)
                .set(
                    mapOf(
                        "userId" to userId,
                        "pendingLinkInviteCode" to code
                    ),
                    SetOptions.merge()
                )
                .await()
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(
                TAG,
                "Could not store pending link invite code",
                e,
                mapOf("userId" to userId)
            )
            throw e
        }
    }

    suspend fun clearPendingLinkInviteCode(userId: String) {
        try {
            firestore.collection("user_private").document(userId)
                .set(
                    mapOf(
                        "userId" to userId,
                        "pendingLinkInviteCode" to ""
                    ),
                    SetOptions.merge()
                )
                .await()
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(
                TAG,
                "Could not clear pending link invite code",
                e,
                mapOf("userId" to userId)
            )
        }
    }

    fun observeUser(userId: String): Flow<UserDocument?> = callbackFlow {
        val ref = firestore.collection("users").document(userId)
        val listener = ref.addSnapshotListener { snap, _ ->
            trySend(snap?.toObject(UserDocument::class.java)?.withResolvedId(snap.id))
        }
        awaitClose { listener.remove() }
    }

    suspend fun generateAndWriteInviteCode(patientId: String, expiryMs: Long): InviteCodeCreateResult {
        return try {
            val existingPrivate = getUserPrivate(patientId)
            val oldCode = existingPrivate?.inviteCode.orEmpty()
            repeat(20) {
                val code = String.format("%06d", Random.nextInt(1_000_000))
                val codeRef = firestore.collection("invite_codes").document(code)
                val existingCode = codeRef.get().await()
                val occupiedByAnotherPatient = existingCode.exists() &&
                    existingCode.toObject(InviteCodeDocument::class.java)?.patientId != patientId
                if (occupiedByAnotherPatient) return@repeat

                val privateDoc = UserPrivateDocument(
                    userId = patientId,
                    email = existingPrivate?.email.orEmpty(),
                    fcmToken = existingPrivate?.fcmToken.orEmpty(),
                    inviteCode = code,
                    inviteCodeExpiry = expiryMs,
                    pendingLinkInviteCode = existingPrivate?.pendingLinkInviteCode.orEmpty()
                )

                firestore.collection("user_private").document(patientId)
                    .set(privateDoc, SetOptions.merge())
                    .await()
                codeRef.set(
                    InviteCodeDocument(
                        code = code,
                        patientId = patientId,
                        expiresAt = expiryMs
                    )
                ).await()

                if (oldCode.isNotBlank() && oldCode != code) {
                    runCatching {
                        val oldCodeRef = firestore.collection("invite_codes").document(oldCode)
                        val oldCodeSnapshot = oldCodeRef.get().await()
                        val canDeleteOldCode = oldCodeSnapshot.exists() &&
                            oldCodeSnapshot.toObject(InviteCodeDocument::class.java)?.patientId == patientId
                        if (canDeleteOldCode) {
                            oldCodeRef.delete().await()
                        }
                    }.onFailure { error ->
                        appDiagnosticsLogger.logFailure(
                            TAG,
                            "Old invite code cleanup failed after generating replacement",
                            error,
                            mapOf("patientId" to patientId, "oldCode" to oldCode)
                        )
                    }
                }

                return InviteCodeCreateResult(code = code)
            }

            appDiagnosticsLogger.logWarning(
                TAG,
                "Could not allocate a free invite code after multiple attempts",
                mapOf("patientId" to patientId)
            )
            InviteCodeCreateResult(errorDetail = "no free code available")
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(TAG, "Could not generate invite code", e, mapOf("patientId" to patientId))
            val detail = when (e) {
                is FirebaseFirestoreException -> e.code.name.replace('_', ' ').lowercase()
                else -> e.message.orEmpty()
            }.ifBlank { "unknown error" }
            InviteCodeCreateResult(errorDetail = detail)
        }
    }

    suspend fun resolveInviteCode(code: String): UserDocument? {
        return try {
            val now = System.currentTimeMillis()
            val inviteSnap = firestore.collection("invite_codes").document(code).get().await()
            if (inviteSnap.exists()) {
                val invite = inviteSnap.toObject(InviteCodeDocument::class.java)
                if (invite != null && invite.expiresAt > now) {
                    return UserDocument(userId = invite.patientId)
                }
            }

            // Legacy fallback: migrate old invite fields if this user has not signed in yet on the new layout.
            val legacyUser = firestore.collection("users")
                .whereEqualTo("inviteCode", code)
                .get().await()
                .documents
                .firstOrNull()
                ?.toObject(UserDocument::class.java)

            if (legacyUser != null) {
                val migratedPrivate = migrateLegacyPrivateUserData(legacyUser.userId)
                if (migratedPrivate != null && migratedPrivate.inviteCode == code && migratedPrivate.inviteCodeExpiry > now) {
                    firestore.collection("invite_codes").document(code)
                        .set(
                            InviteCodeDocument(
                                code = code,
                                patientId = legacyUser.userId,
                                expiresAt = migratedPrivate.inviteCodeExpiry
                            )
                        ).await()
                    return legacyUser
                }
            }
            null
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(TAG, "Could not resolve invite code", e)
            null
        }
    }

    suspend fun clearInviteCode(patientId: String) {
        try {
            val privateDoc = getUserPrivate(patientId)
            val currentCode = privateDoc?.inviteCode.orEmpty()
            if (currentCode.isNotBlank()) {
                firestore.collection("invite_codes").document(currentCode).delete().await()
            }
            firestore.collection("user_private").document(patientId)
                .set(
                    mapOf(
                        "inviteCode" to "",
                        "inviteCodeExpiry" to 0L
                    ),
                    SetOptions.merge()
                ).await()
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(TAG, "Could not clear invite code", e, mapOf("patientId" to patientId))
        }
    }

    suspend fun linkCaregiverToPatient(
        caregiverId: String,
        patientId: String,
        permission: CaregiverPermission = CaregiverPermission.VIEW_ONLY
    ) {
        try {
            val pendingInviteCode = getUserPrivate(caregiverId)?.pendingLinkInviteCode.orEmpty()
            val patientRef = firestore.collection("users").document(patientId)
            val caregiverRef = firestore.collection("users").document(caregiverId)

            appDiagnosticsLogger.logInfo(
                TAG,
                "Starting caregiver link write",
                mapOf(
                    "caregiverId" to caregiverId,
                    "patientId" to patientId,
                    "permission" to permission.name,
                    "pendingInvitePresent" to pendingInviteCode.isNotBlank()
                )
            )

            firestore.runBatch { batch ->
                batch.set(
                    patientRef,
                    mapOf(
                        "linkedCaregivers" to FieldValue.arrayUnion(caregiverId),
                        "caregiverPermissions.$caregiverId" to permission.name
                    ),
                    SetOptions.merge()
                )
                batch.set(
                    caregiverRef,
                    mapOf(
                        "linkedPatients" to FieldValue.arrayUnion(patientId)
                    ),
                    SetOptions.merge()
                )
            }.await()

            appDiagnosticsLogger.logInfo(
                TAG,
                "Caregiver link write committed",
                mapOf("caregiverId" to caregiverId, "patientId" to patientId)
            )
            if (pendingInviteCode.isNotBlank()) {
                runCatching {
                    firestore.collection("invite_codes").document(pendingInviteCode).delete().await()
                }.onFailure {
                    appDiagnosticsLogger.logFailure(
                        TAG,
                        "Invite code cleanup failed after successful caregiver link",
                        it,
                        mapOf("caregiverId" to caregiverId, "patientId" to patientId)
                    )
                }
            }
            clearPendingLinkInviteCode(caregiverId)
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(
                TAG,
                "Could not link caregiver to patient",
                e,
                mapOf("caregiverId" to caregiverId, "patientId" to patientId)
            )
            throw e
        }
    }

    suspend fun debugDumpLinkState(userId: String): String {
        return try {
            val public = firestore.collection("users").document(userId).get().await()
                .toObject(UserDocument::class.java)
            val private = firestore.collection("user_private").document(userId).get().await()
                .toObject(UserPrivateDocument::class.java)

            buildString {
                append("User ")
                append(userId.take(6))
                append(" | roles=")
                append(public?.roles?.joinToString().orEmpty().ifBlank { "none" })
                append(" | linkedPatients=")
                append(public?.linkedPatients?.size ?: 0)
                append(" | linkedCaregivers=")
                append(public?.linkedCaregivers?.size ?: 0)
                append(" | caregiverPermissions=")
                append(public?.caregiverPermissions?.entries?.joinToString { "${it.key.take(6)}=${it.value}" }.orEmpty().ifBlank { "none" })
                append(" | inviteCode=")
                append(private?.inviteCode?.ifBlank { "none" } ?: "none")
                append(" | inviteExpiry=")
                append(private?.inviteCodeExpiry ?: 0L)
                append(" | pendingLinkCode=")
                append(private?.pendingLinkInviteCode?.ifBlank { "none" } ?: "none")
            }
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(
                TAG,
                "Could not dump caregiver link state",
                e,
                mapOf("userId" to userId)
            )
            "Could not load caregiver link state"
        }
    }

    suspend fun updateCaregiverPermission(
        patientId: String,
        caregiverId: String,
        permission: CaregiverPermission
    ) {
        try {
            firestore.collection("users").document(patientId)
                .update("caregiverPermissions.$caregiverId", permission.name)
                .await()
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(
                TAG,
                "Could not update caregiver permission",
                e,
                mapOf("patientId" to patientId, "caregiverId" to caregiverId, "permission" to permission.name)
            )
            throw e
        }
    }

    suspend fun removeCaregiverLink(patientId: String, caregiverId: String) {
        try {
            firestore.collection("users").document(patientId)
                .update(
                    mapOf(
                        "linkedCaregivers" to FieldValue.arrayRemove(caregiverId),
                        "caregiverPermissions.$caregiverId" to FieldValue.delete()
                    )
                )
                .await()
            firestore.collection("users").document(caregiverId)
                .update("linkedPatients", FieldValue.arrayRemove(patientId)).await()
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(
                TAG,
                "Could not remove caregiver link",
                e,
                mapOf("patientId" to patientId, "caregiverId" to caregiverId)
            )
            throw e
        }
    }

    suspend fun getCaregiverPermission(patientId: String, caregiverId: String): CaregiverPermission? {
        val patient = getUser(patientId) ?: return null
        if (caregiverId !in patient.linkedCaregivers) {
            appDiagnosticsLogger.logWarning(
                TAG,
                "Permission-sensitive access denied because caregiver is not linked",
                mapOf("patientId" to patientId, "caregiverId" to caregiverId)
            )
            return null
        }
        return CaregiverPermission.fromStoredValue(patient.caregiverPermissions[caregiverId]).also { permission ->
            appDiagnosticsLogger.logInfo(
                TAG,
                "Resolved caregiver permission mapping",
                mapOf("patientId" to patientId, "caregiverId" to caregiverId, "permission" to permission.name)
            )
        }
    }

    suspend fun syncMedication(userId: String, med: Medication) {
        try {
            val doc = MedicationDocument(
                medicationId = med.id.toString(),
                name = med.name,
                dose = med.dose,
                routineType = med.routineType.name,
                notes = med.notes,
                isActive = med.isActive,
                createdAt = med.createdAt,
                updatedAt = System.currentTimeMillis(),
                routineTypesJson = med.routineTypesJson,
                customTimesJson = med.customTimesJson
            )
            firestore.collection("medications").document(userId)
                .collection("items").document(doc.medicationId).set(doc).await()
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(
                TAG,
                "Could not sync medication",
                e,
                mapOf("userId" to userId, "medicationId" to med.id)
            )
            throw e
        }
    }

    suspend fun getMedications(userId: String): List<MedicationDocument> {
        val allDocuments = getAllMedicationDocuments(userId)
        val activeDocuments = allDocuments.filter { it.isActive }
        appDiagnosticsLogger.logInfo(
            TAG,
            "Loaded medications after local active filtering",
            mapOf(
                "userId" to userId,
                "allCount" to allDocuments.size,
                "activeCount" to activeDocuments.size
            )
        )
        return activeDocuments
    }

    private suspend fun getActiveMedicationDocumentsFromServer(userId: String): List<MedicationDocument> {
        return firestore.collection("medications").document(userId)
            .collection("items")
            .get(Source.SERVER)
            .await()
            .toObjects(MedicationDocument::class.java)
            .filter { it.isActive }
    }

    suspend fun getAllMedicationDocuments(userId: String): List<MedicationDocument> = try {
        firestore.collection("medications").document(userId)
            .collection("items").get(Source.SERVER).await()
            .toObjects(MedicationDocument::class.java)
    } catch (e: Exception) {
        appDiagnosticsLogger.logFailure(
            TAG,
            "Could not load full medication mirror from server, falling back to cache",
            e,
            mapOf("userId" to userId)
        )
        runCatching {
            firestore.collection("medications").document(userId)
                .collection("items").get(Source.CACHE).await()
                .toObjects(MedicationDocument::class.java)
        }.getOrElse { cacheError ->
            appDiagnosticsLogger.logFailure(TAG, "Could not load full medication mirror", cacheError, mapOf("userId" to userId))
            emptyList()
          }
      }

    suspend fun deactivateStaleOrphanedRemoteMedications(
        userId: String,
        localMedicationIds: Set<String>,
        staleBeforeMs: Long
    ): Int {
        val remoteDocuments = getAllMedicationDocuments(userId)
        val orphaned = remoteDocuments.filter { document ->
            document.isActive &&
                document.medicationId.isNotBlank() &&
                document.medicationId !in localMedicationIds &&
                document.updatedAt in 1 until staleBeforeMs
        }

        orphaned.forEach { document ->
            removeRemoteMedicationDocument(userId, document.medicationId)
        }

        if (orphaned.isNotEmpty()) {
            appDiagnosticsLogger.logInfo(
                TAG,
                "Deactivated stale orphaned remote medications",
                mapOf(
                    "userId" to userId,
                    "orphanCount" to orphaned.size,
                    "medicationIds" to orphaned.joinToString(",") { it.medicationId }
                )
            )
        }

        return orphaned.size
    }

    suspend fun forceReconcileRemoteMedications(
        userId: String,
        localMedicationIds: Set<String>
    ): Int {
        val remoteDocuments = getAllMedicationDocuments(userId)
        val orphaned = remoteDocuments.filter { document ->
            document.isActive &&
                document.medicationId.isNotBlank() &&
                document.medicationId !in localMedicationIds
        }

        orphaned.forEach { document ->
            removeRemoteMedicationDocument(userId, document.medicationId)
        }
        updateActiveMedicationCount(userId, localMedicationIds.size)

        appDiagnosticsLogger.logInfo(
            TAG,
            "Force reconciled remote medication mirror",
            mapOf(
                "userId" to userId,
                "localCount" to localMedicationIds.size,
                "deactivatedCount" to orphaned.size
            )
        )

        return orphaned.size
    }

    suspend fun forceRebuildRemoteMedicationMirror(
        userId: String,
        localMedications: List<Medication>
    ): Int {
        val remoteDocuments = getAllMedicationDocuments(userId)
        val activeRemoteCount = remoteDocuments.count { it.isActive }
        val localActiveMedications = localMedications.filter { it.isActive }
        val itemsCollection = firestore.collection("medications").document(userId).collection("items")
        val remoteIds = remoteDocuments.map { it.medicationId }.filter { it.isNotBlank() }.distinct()

        // Debug rebuild needs to be authoritative: remove the whole remote mirror first
        // so stale ghost documents cannot survive through partial merge updates.
        remoteIds.chunked(400).forEach { chunk ->
            firestore.runBatch { batch ->
                chunk.forEach { medicationId ->
                    batch.delete(itemsCollection.document(medicationId))
                }
            }.await()
        }

        localActiveMedications.chunked(400).forEach { chunk ->
            firestore.runBatch { batch ->
                chunk.forEach { medication ->
                    val doc = MedicationDocument(
                        medicationId = medication.id.toString(),
                        name = medication.name,
                        dose = medication.dose,
                        routineType = medication.routineType.name,
                        notes = medication.notes,
                        isActive = medication.isActive,
                        createdAt = medication.createdAt,
                        updatedAt = System.currentTimeMillis(),
                        routineTypesJson = medication.routineTypesJson,
                        customTimesJson = medication.customTimesJson
                    )
                    batch.set(itemsCollection.document(doc.medicationId), doc)
                }
            }.await()
        }
        updateActiveMedicationCount(userId, localActiveMedications.size)

        appDiagnosticsLogger.logInfo(
            TAG,
            "Force rebuilt remote medication mirror from local data",
            mapOf(
                "userId" to userId,
                "remoteDocumentCountDeleted" to remoteIds.size,
                "remoteActiveDeactivated" to activeRemoteCount,
                "localMedicationCount" to localMedications.size,
                "localActiveCount" to localActiveMedications.size
            )
        )

        return activeRemoteCount
    }

    fun observeMedicationDocuments(userId: String): Flow<List<MedicationDocument>> = callbackFlow {
        val ref = firestore.collection("medications").document(userId).collection("items")
        val listener = ref.addSnapshotListener { snap, error ->
            if (error != null) {
                appDiagnosticsLogger.logFailure(
                    TAG,
                    "Medication mirror listener failed",
                    error,
                    mapOf("userId" to userId)
                )
                trySend(emptyList())
                return@addSnapshotListener
            }
            trySend(snap?.toObjects(MedicationDocument::class.java) ?: emptyList())
        }
        awaitClose { listener.remove() }
    }

    suspend fun debugDumpRemoteMedications(userId: String): String {
        return try {
            val snapshot = firestore.collection("medications").document(userId)
                .collection("items")
                .get(Source.SERVER)
                .await()
            val medications = snapshot.documents.map { doc ->
                val model = doc.toObject(MedicationDocument::class.java)
                "doc=${doc.id}, field=${model?.medicationId ?: "null"}, active=${model?.isActive}, name=${model?.name ?: "?"}"
            }
            if (medications.isEmpty()) {
                "Remote medications: none"
            } else {
                buildString {
                    append("Remote medications: ")
                    append(medications.size)
                    append(" | ")
                    append(medications.joinToString(" | "))
                }
            }
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(
                TAG,
                "Could not dump remote medications",
                e,
                mapOf("userId" to userId)
            )
            "Could not load remote medications"
        }
    }

    suspend fun debugDumpCaregiverPatientMedicationReads(caregiverId: String): String {
        return try {
            val caregiver = getUser(caregiverId)
            val patientIds = caregiver?.linkedPatients.orEmpty()
            if (patientIds.isEmpty()) {
                return "Linked patient remote medications: none"
            }

            val results = mutableListOf<String>()
            patientIds.forEach { patientId ->
                val permission = getCaregiverPermission(patientId, caregiverId)?.name ?: "UNKNOWN"
                val summary = try {
                    val medications = firestore.collection("medications").document(patientId)
                        .collection("items").get(Source.SERVER).await()
                        .toObjects(MedicationDocument::class.java)
                    "${patientId.take(6)}:$permission:${medications.size}"
                } catch (e: Exception) {
                    val error = e.message.orEmpty().ifBlank { e::class.java.simpleName }
                    "${patientId.take(6)}:$permission:ERROR:$error"
                }
                results += summary
            }
            "Linked patient remote medications: ${results.joinToString(" | ")}"
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(
                TAG,
                "Could not dump caregiver patient medications",
                e,
                mapOf("caregiverId" to caregiverId)
            )
            "Could not load linked patient remote medications"
        }
    }

    suspend fun deleteMedication(userId: String, medicationId: String) {
        try {
            firestore.collection("medications").document(userId)
                .collection("items").document(medicationId)
                .set(
                    mapOf(
                        "medicationId" to medicationId,
                        "isActive" to false,
                        "updatedAt" to System.currentTimeMillis()
                    ),
                    SetOptions.merge()
                )
                .await()
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(
                TAG,
                "Could not delete medication",
                e,
                mapOf("userId" to userId, "medicationId" to medicationId)
            )
            throw e
        }
    }

    suspend fun removeRemoteMedicationDocument(userId: String, medicationId: String) {
        try {
            firestore.collection("medications").document(userId)
                .collection("items").document(medicationId)
                .delete()
                .await()
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(
                TAG,
                "Could not hard delete remote medication document",
                e,
                mapOf("userId" to userId, "medicationId" to medicationId)
            )
            throw e
        }
    }

    suspend fun syncLog(userId: String, log: LogEntry, medicationName: String = "") {
        try {
            val doc = LogDocument(
                logId = log.id.toString(),
                medicationId = log.medicationId.toString(),
                medicationName = medicationName,
                medicationFingerprint = buildMedicationFingerprint(userId, log.medicationId.toString()),
                timestamp = log.timestamp,
                status = log.status.name,
                routineType = log.routineType.name,
                routineSlotKey = log.routineSlotKey,
                syncedAt = System.currentTimeMillis()
            )
            firestore.collection("logs").document(userId)
                .collection("entries").document(doc.logId).set(doc).await()
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(
                TAG,
                "Could not sync log",
                e,
                mapOf("userId" to userId, "logId" to log.id)
            )
            throw e
        }
    }

    suspend fun getRecentLogs(userId: String, limit: Long = 50): List<LogDocument> = try {
        firestore.collection("logs").document(userId)
            .collection("entries")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(limit).get(Source.SERVER).await()
            .toObjects(LogDocument::class.java)
    } catch (e: Exception) {
        appDiagnosticsLogger.logFailure(
            TAG,
            "Could not load logs from server, falling back to cache",
            e,
            mapOf("userId" to userId)
        )
        runCatching {
            firestore.collection("logs").document(userId)
                .collection("entries")
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .limit(limit).get(Source.CACHE).await()
                .toObjects(LogDocument::class.java)
        }.getOrElse { cacheError ->
            appDiagnosticsLogger.logFailure(TAG, "Could not load logs", cacheError, mapOf("userId" to userId))
            emptyList()
        }
    }

    suspend fun sendPendingAlert(caregiverId: String, patientId: String, medicationName: String) {
        try {
            val permission = getCaregiverPermission(patientId, caregiverId)
            if (permission?.canReceiveEscalationAlerts != true) {
                appDiagnosticsLogger.logWarning(
                    TAG,
                    "Skipped pending alert because caregiver lacks FULL_SUPPORT permission",
                    mapOf("caregiverId" to caregiverId, "patientId" to patientId)
                )
                return
            }
            val alert = mapOf(
                "patientId" to patientId,
                "medicationName" to medicationName,
                "timestamp" to System.currentTimeMillis()
            )
            firestore.collection("users").document(caregiverId)
                .collection("pendingAlerts").add(alert).await()
            appDiagnosticsLogger.logInfo(
                TAG,
                "Pending alert created",
                mapOf("caregiverId" to caregiverId, "patientId" to patientId, "medicationName" to medicationName)
            )
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(
                TAG,
                "Could not send pending alert",
                e,
                mapOf("caregiverId" to caregiverId, "patientId" to patientId)
            )
        }
    }

    fun observePendingAlerts(caregiverId: String): Flow<List<Map<String, Any>>> = callbackFlow {
        val ref = firestore.collection("users").document(caregiverId)
            .collection("pendingAlerts")
        val listener = ref.addSnapshotListener { snap, _ ->
            val alerts = snap?.documents?.mapNotNull { it.data } ?: emptyList()
            trySend(alerts)
        }
        awaitClose { listener.remove() }
    }

    private fun conversationId(uid1: String, uid2: String) =
        listOf(uid1, uid2).sorted().joinToString("_")

    suspend fun ensureConversation(userId1: String, userId2: String): String {
        val convoId = conversationId(userId1, userId2)
        val participants = listOf(userId1, userId2).sorted()
        val doc = ConversationDocument(
            conversationId = convoId,
            participantIds = participants,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        firestore.collection("conversations").document(convoId)
            .set(doc, SetOptions.merge())
            .await()
        return convoId
    }

    suspend fun sendMessage(senderId: String, receiverId: String, text: String, isTemplate: Boolean = false) {
        try {
            val convoId = ensureConversation(senderId, receiverId)
            val msg = MessageDocument(
                senderId = senderId,
                receiverId = receiverId,
                text = text,
                timestamp = System.currentTimeMillis(),
                isTemplate = isTemplate
            )
            val ref = firestore.collection("messages").document(convoId)
                .collection("items").document()
            val withId = msg.copy(messageId = ref.id)
            ref.set(withId).await()
            firestore.collection("conversations").document(convoId)
                .set(mapOf("updatedAt" to msg.timestamp), SetOptions.merge())
                .await()
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(
                TAG,
                "Could not send message",
                e,
                mapOf("senderId" to senderId, "receiverId" to receiverId)
            )
        }
    }

    fun observeMessages(userId1: String, userId2: String): Flow<List<MessageDocument>> = callbackFlow {
        val convoId = conversationId(userId1, userId2)
        val ref = firestore.collection("messages").document(convoId)
            .collection("items").orderBy("timestamp")
        val listener = ref.addSnapshotListener { snap, _ ->
            val msgs = snap?.toObjects(MessageDocument::class.java) ?: emptyList()
            trySend(msgs)
        }
        awaitClose { listener.remove() }
    }

    suspend fun getPatientMedications(caregiverId: String, patientId: String): List<MedicationDocument> {
        return if (hasLinkedAccess(caregiverId, patientId)) {
            try {
                val medications = getActiveMedicationDocumentsFromServer(patientId)
                appDiagnosticsLogger.logInfo(
                    TAG,
                    "Permission-sensitive medication read allowed",
                    mapOf(
                        "caregiverId" to caregiverId,
                        "patientId" to patientId,
                        "count" to medications.size,
                        "source" to "SERVER"
                    )
                )
                medications
            } catch (e: Exception) {
                appDiagnosticsLogger.logFailure(
                    TAG,
                    "Could not load patient medications from server",
                    e,
                    mapOf("caregiverId" to caregiverId, "patientId" to patientId)
                )
                emptyList()
            }
        } else {
            appDiagnosticsLogger.logWarning(
                TAG,
                "Permission-sensitive medication read denied",
                mapOf("caregiverId" to caregiverId, "patientId" to patientId)
            )
            emptyList()
        }
    }

    suspend fun getPatientMedicationDocument(
        caregiverId: String,
        patientId: String,
        medicationId: String
    ): MedicationDocument? {
        return if (hasLinkedAccess(caregiverId, patientId)) {
            try {
                firestore.collection("medications").document(patientId)
                    .collection("items").document(medicationId)
                    .get(Source.SERVER)
                    .await()
                    .toObject(MedicationDocument::class.java)
            } catch (e: Exception) {
                appDiagnosticsLogger.logFailure(
                    TAG,
                    "Could not load patient medication document",
                    e,
                    mapOf("caregiverId" to caregiverId, "patientId" to patientId, "medicationId" to medicationId)
                )
                null
            }
        } else {
            appDiagnosticsLogger.logWarning(
                TAG,
                "Permission-sensitive medication document read denied",
                mapOf("caregiverId" to caregiverId, "patientId" to patientId, "medicationId" to medicationId)
            )
            null
        }
    }

    suspend fun upsertPatientMedication(
        patientId: String,
        medicationDocument: MedicationDocument
    ): MedicationDocument {
        val resolved = medicationDocument.copy(
            medicationId = medicationDocument.medicationId.ifBlank { System.currentTimeMillis().toString() },
            updatedAt = System.currentTimeMillis(),
            createdAt = medicationDocument.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis()
        )
        firestore.collection("medications").document(patientId)
            .collection("items").document(resolved.medicationId)
            .set(resolved, SetOptions.merge())
            .await()
        return resolved
    }

    suspend fun deactivatePatientMedication(patientId: String, medicationId: String) {
        removeRemoteMedicationDocument(patientId, medicationId)
    }

    suspend fun getPatientRecentLogs(caregiverId: String, patientId: String): List<LogDocument> {
        return if (hasLinkedAccess(caregiverId, patientId)) {
            appDiagnosticsLogger.logInfo(
                TAG,
                "Permission-sensitive log read allowed",
                mapOf("caregiverId" to caregiverId, "patientId" to patientId)
            )
            getRecentLogs(patientId, 30)
        } else {
            appDiagnosticsLogger.logWarning(
                TAG,
                "Permission-sensitive log read denied",
                mapOf("caregiverId" to caregiverId, "patientId" to patientId)
            )
            emptyList()
        }
    }

    suspend fun caregiverCanManageMedications(caregiverId: String, patientId: String): Boolean {
        val allowed = getCaregiverPermission(patientId, caregiverId)?.canManageMedications == true
        appDiagnosticsLogger.logInfo(
            TAG,
            "Permission-sensitive medication write check completed",
            mapOf("caregiverId" to caregiverId, "patientId" to patientId, "allowed" to allowed)
        )
        return allowed
    }

    suspend fun writeAuditEntry(patientId: String, entry: AuditEntry) {
        appendAuditEntryOrThrow(patientId, entry)
    }

    suspend fun getAuditEntries(patientId: String, limit: Long = 100): List<AuditEntry> = try {
        firestore.collection("audit").document(patientId)
            .collection("entries")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(limit)
            .get().await()
            .toObjects(AuditEntry::class.java)
    } catch (e: Exception) {
        appDiagnosticsLogger.logFailure(
            TAG,
            "Could not load audit entries",
            e,
            mapOf("patientId" to patientId)
        )
        emptyList()
    }

    suspend fun appendAuditEntryOrThrow(patientId: String, entry: AuditEntry): AuditEntry {
        val target = if (entry.auditId.isBlank()) {
            firestore.collection("audit").document(patientId)
                .collection("entries").document()
        } else {
            firestore.collection("audit").document(patientId)
                .collection("entries").document(entry.auditId)
        }
        val resolved = entry.copy(auditId = target.id, targetPatientId = patientId)
        try {
            val existing = target.get().await()
            if (existing.exists()) {
                throw IllegalStateException("Audit entry ${resolved.auditId} already exists.")
            }
            target.set(resolved).await()
            return resolved
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(
                TAG,
                "Could not write audit entry",
                e,
                mapOf("patientId" to patientId, "auditId" to resolved.auditId)
            )
            throw e
        }
    }

    private suspend fun hasLinkedAccess(caregiverId: String, patientId: String): Boolean {
        return getCaregiverPermission(patientId, caregiverId) != null
    }

    private suspend fun buildMedicationFingerprint(userId: String, medicationId: String): String {
        return try {
            val medication = firestore.collection("medications").document(userId)
                .collection("items").document(medicationId)
                .get().await()
                .toObject(MedicationDocument::class.java)
            medication?.let {
                listOf(
                    it.name.trim().lowercase(),
                    it.dose.trim().lowercase(),
                    it.routineType.trim(),
                    it.notes.trim().lowercase(),
                    it.createdAt.toString(),
                    it.routineTypesJson.trim(),
                    it.customTimesJson.trim()
                ).joinToString("|")
            }.orEmpty()
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(
                TAG,
                "Could not build medication fingerprint",
                e,
                mapOf("userId" to userId, "medicationId" to medicationId)
            )
            ""
        }
    }

    private suspend fun migrateLegacyPrivateUserData(userId: String): UserPrivateDocument? {
        val userRef = firestore.collection("users").document(userId)
        val privateRef = firestore.collection("user_private").document(userId)
        val privateSnap = privateRef.get().await()
        if (privateSnap.exists()) {
            return privateSnap.toObject(UserPrivateDocument::class.java)
        }

        val userSnap = userRef.get().await()
        if (!userSnap.exists()) return null
        val data = userSnap.data ?: return null
        val email = data["email"] as? String ?: ""
        val fcmToken = data["fcmToken"] as? String ?: ""
        val inviteCode = data["inviteCode"] as? String ?: ""
        val inviteCodeExpiry = (data["inviteCodeExpiry"] as? Number)?.toLong() ?: 0L
        if (email.isBlank() && fcmToken.isBlank() && inviteCode.isBlank() && inviteCodeExpiry == 0L) return null

        val privateDoc = UserPrivateDocument(
            userId = userId,
            email = email,
            fcmToken = fcmToken,
            inviteCode = inviteCode,
            inviteCodeExpiry = inviteCodeExpiry
        )
        privateRef.set(privateDoc).await()
        userRef.update(
            mapOf(
                "email" to FieldValue.delete(),
                "fcmToken" to FieldValue.delete(),
                "inviteCode" to FieldValue.delete(),
                "inviteCodeExpiry" to FieldValue.delete()
            )
        ).await()
        if (inviteCode.isNotBlank() && inviteCodeExpiry > System.currentTimeMillis()) {
            firestore.collection("invite_codes").document(inviteCode)
                .set(
                    InviteCodeDocument(
                        code = inviteCode,
                        patientId = userId,
                        expiresAt = inviteCodeExpiry
                    )
                ).await()
        }
        appDiagnosticsLogger.logInfo(TAG, "Migrated legacy private fields into user_private", mapOf("userId" to userId))
        return privateDoc
    }

    private fun UserDocument.withResolvedId(documentId: String): UserDocument {
        return if (userId.isBlank()) copy(userId = documentId) else this
    }
}
