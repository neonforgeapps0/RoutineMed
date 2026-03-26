package com.routinemed.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.routinemed.app.data.remote.AuthService
import com.routinemed.app.data.remote.FirestoreService
import com.routinemed.app.data.remote.models.MessageDocument
import com.routinemed.app.data.remote.models.UserDocument
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LinkedPersonUiModel(
    val userId: String,
    val displayName: String
)

@HiltViewModel
class PatientCommunicationViewModel @Inject constructor(
    private val authService: AuthService,
    private val firestoreService: FirestoreService
) : ViewModel() {
    private val _linkedCaregivers = MutableStateFlow<List<LinkedPersonUiModel>>(emptyList())
    val linkedCaregivers: StateFlow<List<LinkedPersonUiModel>> = _linkedCaregivers.asStateFlow()

    private val _messages = MutableStateFlow<List<MessageDocument>>(emptyList())
    val messages: StateFlow<List<MessageDocument>> = _messages.asStateFlow()

    fun loadLinkedCaregivers() {
        val userId = authService.userId ?: return
        viewModelScope.launch {
            firestoreService.observeUser(userId).collect { patientDoc ->
                val caregivers = patientDoc?.linkedCaregivers.orEmpty()
                    .mapNotNull { caregiverId ->
                        firestoreService.getUser(caregiverId)?.toUiModel()
                    }
                _linkedCaregivers.value = caregivers
            }
        }
    }

    fun observeMessages(caregiverId: String) {
        val userId = authService.userId ?: return
        viewModelScope.launch {
            firestoreService.ensureConversation(userId, caregiverId)
            firestoreService.observeMessages(userId, caregiverId).collect {
                _messages.value = it
            }
        }
    }

    fun sendMessage(caregiverId: String, text: String, isTemplate: Boolean = false) {
        val userId = authService.userId ?: return
        viewModelScope.launch {
            firestoreService.sendMessage(userId, caregiverId, text, isTemplate)
        }
    }

    private fun UserDocument.toUiModel(): LinkedPersonUiModel {
        return LinkedPersonUiModel(
            userId = userId,
            displayName = displayName.ifBlank { "Caregiver" }
        )
    }
}
