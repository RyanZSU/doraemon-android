package com.doraemon.toolbox.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doraemon.toolbox.data.api.ApiException
import com.doraemon.toolbox.data.auth.AuthGateway
import com.doraemon.toolbox.data.model.UserProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AuthUiState(
    val loading: Boolean = false,
    val error: String? = null,
)

class AuthViewModel(private val gateway: AuthGateway) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    fun login(phone: String, password: String, onSuccess: (UserProfile) -> Unit) {
        if (_uiState.value.loading) {
            return
        }
        val validationError = validateLogin(phone, password)
        if (validationError != null) {
            _uiState.value = AuthUiState(error = validationError)
            return
        }
        perform(onSuccess) {
            gateway.login(phone.trim(), password)
        }
    }

    fun register(
        inviteCode: String,
        phone: String,
        password: String,
        confirmPassword: String,
        nickname: String,
        onSuccess: (UserProfile) -> Unit,
    ) {
        if (_uiState.value.loading) {
            return
        }
        val validationError = validateRegistration(
            inviteCode = inviteCode,
            phone = phone,
            password = password,
            confirmPassword = confirmPassword,
            nickname = nickname,
        )
        if (validationError != null) {
            _uiState.value = AuthUiState(error = validationError)
            return
        }
        perform(onSuccess) {
            gateway.register(
                inviteCode = inviteCode.trim().uppercase(),
                phone = phone.trim(),
                password = password,
                nickname = nickname.trim().ifBlank { null },
            )
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    private fun perform(
        onSuccess: (UserProfile) -> Unit,
        action: suspend () -> UserProfile,
    ) {
        viewModelScope.launch {
            _uiState.value = AuthUiState(loading = true)
            try {
                val user = action()
                _uiState.value = AuthUiState()
                onSuccess(user)
            } catch (error: ApiException) {
                _uiState.value = AuthUiState(
                    error = error.message ?: "操作失败，请稍后重试",
                )
            }
        }
    }
}