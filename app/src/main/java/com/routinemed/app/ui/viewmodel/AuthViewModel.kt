package com.routinemed.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.routinemed.app.data.preferences.UserPreferences
import com.routinemed.app.data.remote.AuthResult
import com.routinemed.app.data.remote.AuthService
import com.routinemed.app.data.remote.FirestoreService
import com.routinemed.app.data.sync.SyncManager
import com.routinemed.app.safety.AppDiagnosticsLogger
import com.routinemed.app.safety.BackupRestoreCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class AuthUiState {
    object Idle : AuthUiState()
    object Loading : AuthUiState()
    data class Success(val needsRoleSelection: Boolean) : AuthUiState()
    data class Error(val message: String) : AuthUiState()
}

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authService: AuthService,
    private val firestoreService: FirestoreService,
    private val userPreferences: UserPreferences,
    private val syncManager: SyncManager,
    private val backupRestoreCoordinator: BackupRestoreCoordinator,
    private val appDiagnosticsLogger: AppDiagnosticsLogger
) : ViewModel() {

    private val _uiState = MutableStateFlow<AuthUiState>(AuthUiState.Idle)
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    fun register(email: String, password: String, displayName: String) {
        viewModelScope.launch {
            _uiState.value = AuthUiState.Loading
            when (val result = authService.register(email.trim(), password, displayName.trim())) {
                is AuthResult.Success -> {
                    val uid = result.user.uid
                    userPreferences.setUserId(uid)
                    userPreferences.setUserDisplayName(displayName.trim())
                    userPreferences.setUserRoles(setOf("PATIENT"))
                    syncManager.schedulePeriodic()
                    _uiState.value = AuthUiState.Success(needsRoleSelection = true)
                }
                is AuthResult.Error -> _uiState.value = AuthUiState.Error(result.message)
            }
        }
    }

    fun signIn(email: String, password: String) {
        viewModelScope.launch {
            _uiState.value = AuthUiState.Loading
            when (val result = authService.signIn(email.trim(), password)) {
                is AuthResult.Success -> {
                    val uid = result.user.uid
                    val doc = authService.fetchUserDocument(uid)
                    val roles = doc?.roles.orEmpty().toSet().ifEmpty { setOf("PATIENT") }
                    userPreferences.setUserId(uid)
                    userPreferences.setUserDisplayName(doc?.displayName ?: "")
                    userPreferences.setUserRoles(roles)
                    val preferredMode = userPreferences.currentMode
                    val currentMode = preferredMode.first()
                    val nextMode = when {
                        currentMode == "CAREGIVER" && "CAREGIVER" in roles -> "CAREGIVER"
                        currentMode == "PATIENT" && "PATIENT" in roles -> "PATIENT"
                        "PATIENT" in roles -> "PATIENT"
                        else -> "CAREGIVER"
                    }
                    userPreferences.setCurrentMode(nextMode)
                    syncManager.schedulePeriodic()
                    syncManager.triggerImmediateSync()
                    val restoreResult = backupRestoreCoordinator.restoreForCurrentUser()
                    appDiagnosticsLogger.logInfo(
                        "AuthViewModel",
                        "Restore completed after sign-in",
                        mapOf("result" to restoreResult::class.java.simpleName)
                    )
                    _uiState.value = AuthUiState.Success(needsRoleSelection = false)
                }
                is AuthResult.Error -> _uiState.value = AuthUiState.Error(result.message)
            }
        }
    }

    fun saveRoles(roles: List<String>) {
        viewModelScope.launch {
            val uid = authService.userId ?: return@launch
            authService.saveRoles(uid, roles)
            userPreferences.setUserRoles(roles.toSet())
            // Set initial mode based on first role
            val mode = if ("CAREGIVER" in roles) "CAREGIVER" else "PATIENT"
            userPreferences.setCurrentMode(mode)
            _uiState.value = AuthUiState.Success(needsRoleSelection = false)
        }
    }

    fun signOut() {
        viewModelScope.launch {
            syncManager.cancel()
            authService.signOut()
            userPreferences.clearUserSession()
            _uiState.value = AuthUiState.Idle
        }
    }

    fun resetState() { _uiState.value = AuthUiState.Idle }
}
