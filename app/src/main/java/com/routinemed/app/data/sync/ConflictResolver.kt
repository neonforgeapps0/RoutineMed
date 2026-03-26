package com.routinemed.app.data.sync

import com.routinemed.app.data.remote.models.MedicationDocument
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Resolves conflicts between local Room records and remote Firestore documents.
 * Strategy: latest `updatedAt` timestamp wins.
 */
@Singleton
class ConflictResolver @Inject constructor() {

    /**
     * Given a local medication's updatedAt and a remote document, returns which
     * version is authoritative — or null if remote wins (caller should overwrite local).
     */
    fun resolveRemoteMedication(
        localUpdatedAt: Long,
        remote: MedicationDocument
    ): ConflictResolution {
        return if (localUpdatedAt >= remote.updatedAt) {
            ConflictResolution.USE_LOCAL
        } else {
            ConflictResolution.USE_REMOTE
        }
    }

    enum class ConflictResolution { USE_LOCAL, USE_REMOTE }
}
