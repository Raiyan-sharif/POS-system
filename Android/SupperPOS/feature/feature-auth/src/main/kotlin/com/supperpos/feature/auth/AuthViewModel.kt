package com.supperpos.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.supperpos.core.common.AppResult
import com.supperpos.core.data.auth.SessionManager
import com.supperpos.core.data.auth.SessionState
import com.supperpos.core.model.StaffUser
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PinLockUiState(
    val businessName: String = "",
    val branchName: String = "",
    val staffList: List<StaffUser> = emptyList(),
    val selectedUserId: String? = null,
    val enteredPin: String = "",
    val errorMessage: String? = null,
    val isUnlocking: Boolean = false
)

@HiltViewModel
class AuthViewModel @Inject constructor(private val sessionManager: SessionManager) : ViewModel() {

    private val _uiState = MutableStateFlow(PinLockUiState())
    val uiState: StateFlow<PinLockUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            sessionManager.sessionState.collect { session ->
                if (session is SessionState.Locked) {
                    _uiState.update { current ->
                        current.copy(
                            businessName = session.business.name,
                            branchName = session.branch.name,
                            staffList = session.staffList,
                            selectedUserId = current.selectedUserId
                                ?.takeIf { id -> session.staffList.any { it.id == id } }
                                ?: session.selectedUserId,
                            enteredPin = "",
                            errorMessage = null
                        )
                    }
                }
            }
        }
    }

    fun selectStaff(userId: String) {
        _uiState.update { it.copy(selectedUserId = userId, enteredPin = "", errorMessage = null) }
    }

    fun appendDigit(digit: String) {
        _uiState.update { current ->
            if (current.enteredPin.length >= 6) return@update current
            current.copy(enteredPin = current.enteredPin + digit, errorMessage = null)
        }
    }

    fun backspace() {
        _uiState.update { current ->
            if (current.enteredPin.isEmpty()) return@update current
            current.copy(enteredPin = current.enteredPin.dropLast(1), errorMessage = null)
        }
    }

    fun clearPin() {
        _uiState.update { it.copy(enteredPin = "", errorMessage = null) }
    }

    fun unlock() {
        val state = _uiState.value
        val userId = state.selectedUserId ?: return
        if (state.enteredPin.length !in 4..6) {
            _uiState.update { it.copy(errorMessage = "Enter a 4 to 6 digit PIN") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isUnlocking = true, errorMessage = null) }
            when (val res = sessionManager.unlockWithPin(userId, state.enteredPin)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(isUnlocking = false, enteredPin = "", errorMessage = null)
                }
                is AppResult.Error -> _uiState.update {
                    it.copy(isUnlocking = false, enteredPin = "", errorMessage = res.message)
                }
            }
        }
    }
}
