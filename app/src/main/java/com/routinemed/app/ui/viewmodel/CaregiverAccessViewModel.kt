package com.routinemed.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.routinemed.app.data.remote.AuthService
import com.routinemed.app.data.remote.FirestoreService
import com.routinemed.app.data.remote.models.AuditEntry
import com.routinemed.app.data.remote.models.CaregiverPermission
import com.routinemed.app.data.remote.models.UserDocument
import com.routinemed.app.safety.CaregiverAccessCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LinkedCaregiverUiModel(
    val userId: String,
    val displayName: String,
    val permission: CaregiverPermission
)

data class CaregiverAccessUiState(
    val linkedCaregivers: List<LinkedCaregiverUiModel> = emptyList(),
    val auditEntries: List<AuditEntry> = emptyList(),
    val isLoading: Boolean = false,
    val message: String? = null
)

@HiltViewModel
class CaregiverAccessViewModel @Inject constructor(
    private val authService: AuthService,
    private val firestoreService: FirestoreService,
    private val caregiverAccessCoordinator: CaregiverAccessCoordinator
) : ViewModel() {

    private val _uiState = MutableStateFlow(CaregiverAccessUiState(isLoading = true))
    val uiState: StateFlow<CaregiverAccessUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        val patientId = authService.userId ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, message = null)
            val user = firestoreService.getUser(patientId)
            val caregivers = user?.linkedCaregivers.orEmpty()
                .mapNotNull { caregiverId ->
                    val caregiver = firestoreService.getUser(caregiverId) ?: return@mapNotNull null
                    caregiver.toUiModel(
                        firestoreService.getCaregiverPermission(patientId, caregiverId)
                            ?: CaregiverPermission.VIEW_ONLY
                    )
                }
            val audits = firestoreService.getAuditEntries(patientId, 100)
            _uiState.value = CaregiverAccessUiState(
                linkedCaregivers = caregivers,
                auditEntries = audits,
                isLoading = false
            )
        }
    }

    fun updatePermission(caregiverId: String, permission: CaregiverPermission) {
        val patientId = authService.userId ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, message = null)
            runCatching {
                caregiverAccessCoordinator.updateCaregiverPermission(patientId, caregiverId, permission)
            }.onSuccess {
                refreshWithMessage("Access changed to ${permission.label.lowercase()}.")
            }.onFailure {
                refreshWithMessage("Could not update caregiver access.")
            }
        }
    }

    fun removeCaregiver(caregiverId: String) {
        val patientId = authService.userId ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, message = null)
            runCatching {
                caregiverAccessCoordinator.removeCaregiverLink(patientId, caregiverId)
            }.onSuccess {
                refreshWithMessage("Caregiver access removed.")
            }.onFailure {
                refreshWithMessage("Could not remove caregiver access.")
            }
        }
    }

    fun clearMessage() {
        _uiState.value = _uiState.value.copy(message = null)
    }

    private suspend fun refreshWithMessage(message: String) {
        val patientId = authService.userId ?: return
        val user = firestoreService.getUser(patientId)
        val caregivers = user?.linkedCaregivers.orEmpty()
            .mapNotNull { caregiverId ->
                val caregiver = firestoreService.getUser(caregiverId) ?: return@mapNotNull null
                caregiver.toUiModel(
                    firestoreService.getCaregiverPermission(patientId, caregiverId)
                        ?: CaregiverPermission.VIEW_ONLY
                )
            }
        val audits = firestoreService.getAuditEntries(patientId, 100)
        _uiState.value = CaregiverAccessUiState(
            linkedCaregivers = caregivers,
            auditEntries = audits,
            isLoading = false,
            message = message
        )
    }

    private fun UserDocument.toUiModel(permission: CaregiverPermission): LinkedCaregiverUiModel {
        return LinkedCaregiverUiModel(
            userId = userId,
            displayName = displayName.ifBlank { "Caregiver" },
            permission = permission
        )
    }
}
