package com.routinemed.app.ui.viewmodel

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestoreException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.routinemed.app.data.remote.AuthService
import com.routinemed.app.data.remote.FirestoreService
import com.routinemed.app.data.remote.models.CaregiverPermission
import com.routinemed.app.data.remote.models.LogDocument
import com.routinemed.app.data.remote.models.MedicationDocument
import com.routinemed.app.data.remote.models.MessageDocument
import com.routinemed.app.data.remote.models.UserDocument
import com.routinemed.app.safety.CaregiverAccessCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PatientSummary(
    val user: UserDocument,
    val medications: List<MedicationDocument>,
    val recentLogs: List<LogDocument>,
    val permission: CaregiverPermission,
    val medicationCount: Int = medications.size
)

sealed class InviteUiState {
    object Idle : InviteUiState()
    object Loading : InviteUiState()
    data class CodeGenerated(val code: String) : InviteUiState()
    object Linked : InviteUiState()
    data class Error(val message: String) : InviteUiState()
}

@HiltViewModel
class CaregiverViewModel @Inject constructor(
    private val authService: AuthService,
    private val firestoreService: FirestoreService,
    private val caregiverAccessCoordinator: CaregiverAccessCoordinator
) : ViewModel() {
    companion object {
        private const val TAG = "CaregiverViewModel"
    }

    private val _linkedPatients = MutableStateFlow<List<PatientSummary>>(emptyList())
    val linkedPatients: StateFlow<List<PatientSummary>> = _linkedPatients.asStateFlow()

    private val _inviteState = MutableStateFlow<InviteUiState>(InviteUiState.Idle)
    val inviteState: StateFlow<InviteUiState> = _inviteState.asStateFlow()

    private val _messages = MutableStateFlow<List<MessageDocument>>(emptyList())
    val messages: StateFlow<List<MessageDocument>> = _messages.asStateFlow()

    private val _currentPatient = MutableStateFlow<PatientSummary?>(null)
    val currentPatient: StateFlow<PatientSummary?> = _currentPatient.asStateFlow()
    private var linkedPatientsObserverJob: Job? = null
    private var currentPatientObserverJob: Job? = null
    private var messagesObserverJob: Job? = null

    // ── Patient list ───────────────────────────────────────────────────────────

    fun loadLinkedPatients() {
        val uid = authService.userId ?: return
        linkedPatientsObserverJob?.cancel()
        linkedPatientsObserverJob = viewModelScope.launch {
            refreshLinkedPatients()
            firestoreService.observeUser(uid).collect {
                refreshLinkedPatients()
            }
        }
    }

    fun refreshLinkedPatients() {
        val uid = authService.userId ?: return
        viewModelScope.launch {
            val caregiverDoc = firestoreService.getUser(uid)
            val patientIds = caregiverDoc?.linkedPatients.orEmpty()
            val summaries = patientIds.mapNotNull { patientId ->
                buildPatientSummary(
                    caregiverId = uid,
                    patientId = patientId,
                    existingSummary = _linkedPatients.value.firstOrNull { it.user.userId == patientId }
                )
            }
            _linkedPatients.value = summaries
        }
    }

    fun refreshPatientCountOnly(patientId: String) {
        viewModelScope.launch {
            val refreshedUser = firestoreService.getUser(patientId) ?: return@launch
            _linkedPatients.value = _linkedPatients.value.map { existing ->
                if (existing.user.userId == patientId) {
                    existing.copy(
                        user = refreshedUser,
                        medicationCount = refreshedUser.activeMedicationCount
                    )
                } else {
                    existing
                }
            }
            _currentPatient.value = _currentPatient.value?.let { current ->
                if (current.user.userId == patientId) {
                    current.copy(
                        user = refreshedUser,
                        medicationCount = refreshedUser.activeMedicationCount
                    )
                } else {
                    current
                }
            }
        }
    }

    fun loadPatient(patientId: String) {
        observeCurrentPatient(patientId)
        viewModelScope.launch {
            val caregiverId = authService.userId ?: return@launch
            val summary = buildPatientSummary(
                caregiverId = caregiverId,
                patientId = patientId,
                existingSummary = _currentPatient.value
            ) ?: return@launch
            Log.d(
                TAG,
                "loadPatient: ${summary.user.userId} -> meds=${summary.medications.size} " +
                    "count=${summary.medicationCount} logs=${summary.recentLogs.size}"
            )
            _currentPatient.value = summary
            _linkedPatients.value = _linkedPatients.value.map { existing ->
                if (existing.user.userId == patientId) summary else existing
            }
        }
    }

    private fun observeCurrentPatient(patientId: String) {
        if (currentPatientObserverJob?.isActive == true &&
            _currentPatient.value?.user?.userId == patientId
        ) {
            return
        }

        currentPatientObserverJob?.cancel()
        currentPatientObserverJob = viewModelScope.launch {
            firestoreService.observeUser(patientId).collect { observedUser ->
                val user = observedUser ?: return@collect
                val existing = _currentPatient.value
                if (existing?.user?.userId != patientId) return@collect

                if (user.activeMedicationCount == 0 && existing.medications.isNotEmpty()) {
                    val cleared = existing.copy(
                        user = user,
                        medications = emptyList(),
                        medicationCount = 0
                    )
                    _currentPatient.value = cleared
                    _linkedPatients.value = _linkedPatients.value.map { patient ->
                        if (patient.user.userId == patientId) cleared else patient
                    }
                } else {
                    _currentPatient.value = existing.copy(
                        user = user,
                        medicationCount = user.activeMedicationCount
                    )
                    _linkedPatients.value = _linkedPatients.value.map { patient ->
                        if (patient.user.userId == patientId) {
                            patient.copy(
                                user = user,
                                medicationCount = user.activeMedicationCount
                            )
                        } else {
                            patient
                        }
                    }
                    if (user.activeMedicationCount != existing.medicationCount) {
                        loadPatient(patientId)
                    }
                }
            }
        }
    }

    // ── Invite code (patient generates, caregiver enters) ─────────────────────

    /** Patient calls this to generate their 6-digit invite code. */
    fun generateInviteCode() {
        val uid = authService.userId ?: return
        viewModelScope.launch {
            _inviteState.value = InviteUiState.Loading
            val expiry = System.currentTimeMillis() + (24 * 60 * 60 * 1000L)
            val result = firestoreService.generateAndWriteInviteCode(uid, expiry)
            _inviteState.value = if (result.code != null) {
                InviteUiState.CodeGenerated(result.code)
            } else {
                val detail = result.errorDetail.orEmpty().ifBlank { "unknown error" }
                InviteUiState.Error("Could not create a code right now. $detail.")
            }
        }
    }

    /** Caregiver calls this after entering a patient's invite code. */
    fun enterInviteCode(code: String) {
        val caregiverId = authService.userId ?: return
        viewModelScope.launch {
            try {
                _inviteState.value = InviteUiState.Loading
                val patient = firestoreService.resolveInviteCode(code.trim())
                if (patient == null) {
                    _inviteState.value = InviteUiState.Error("Code not found or expired.")
                    return@launch
                }
                firestoreService.setPendingLinkInviteCode(caregiverId, code.trim())
                caregiverAccessCoordinator.linkCaregiverToPatient(
                    caregiverId = caregiverId,
                    patientId = patient.userId,
                    permission = CaregiverPermission.VIEW_ONLY
                )
                _inviteState.value = InviteUiState.Linked
            } catch (e: Exception) {
                val detail = when (e) {
                    is FirebaseFirestoreException -> e.code.name.replace('_', ' ').lowercase()
                    else -> e.message.orEmpty()
                }.ifBlank { "unknown error" }
                _inviteState.value = InviteUiState.Error(
                    "Could not link this patient right now. $detail."
                )
            }
        }
    }

    fun resetInviteState() { _inviteState.value = InviteUiState.Idle }

    // ── Messaging ──────────────────────────────────────────────────────────────

    fun observeMessages(patientId: String) {
        val uid = authService.userId ?: return
        messagesObserverJob?.cancel()
        messagesObserverJob = viewModelScope.launch {
            firestoreService.ensureConversation(uid, patientId)
            firestoreService.observeMessages(uid, patientId).collect {
                _messages.value = it
            }
        }
    }

    fun sendMessage(receiverId: String, text: String, isTemplate: Boolean = false) {
        val uid = authService.userId ?: return
        viewModelScope.launch {
            firestoreService.sendMessage(uid, receiverId, text, isTemplate)
        }
    }

    // ── Remote alerts ──────────────────────────────────────────────────────────

    fun sendRemoteAlert(caregiverId: String, patientId: String, medicationName: String) {
        viewModelScope.launch {
            firestoreService.sendPendingAlert(caregiverId, patientId, medicationName)
        }
    }

    private suspend fun buildPatientSummary(
        caregiverId: String,
        patientId: String,
        existingSummary: PatientSummary? = null
    ): PatientSummary? {
        return try {
            val user = firestoreService.getUser(patientId) ?: return null
            val permission = firestoreService.getCaregiverPermission(patientId, caregiverId)
                ?: existingSummary?.permission
                ?: return null
            val meds = runCatching { firestoreService.getPatientMedications(caregiverId, patientId) }
                .getOrDefault(emptyList())
            val logs = runCatching { firestoreService.getPatientRecentLogs(caregiverId, patientId) }
                .getOrDefault(emptyList())
            val medicationCount = when {
                user.activeMedicationCount >= 0 -> user.activeMedicationCount
                meds.isNotEmpty() -> meds.size
                existingSummary != null -> existingSummary.medicationCount
                else -> 0
            }
            val summary = PatientSummary(user, meds, logs, permission, medicationCount)
            Log.d(
                TAG,
                "patientSummary: ${user.userId} -> meds=${meds.size} count=$medicationCount logs=${logs.size}"
            )
            summary
        } catch (_: Exception) {
            null
        }
    }
}
