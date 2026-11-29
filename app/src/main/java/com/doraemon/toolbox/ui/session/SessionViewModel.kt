package com.doraemon.toolbox.ui.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doraemon.toolbox.data.api.ApiException
import com.doraemon.toolbox.data.auth.AuthGateway
import com.doraemon.toolbox.data.model.UserProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface SessionState {
    data object Loading : SessionState

    data object LoggedOut : SessionState

    data class LoggedIn(val user: UserProfile) : SessionState

    data class ConnectionError(val message: String) : SessionState
}

class SessionViewModel(private val gateway: AuthGateway) : ViewModel() {

    private val _state = MutableStateFlow<SessionState>(SessionState.Loading)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    init {
        restore()
    }

    fun restore() {
        viewModelScope.launch {
            _state.value = SessionState.Loading
            try {
                val user = gateway.restoreSession()
                _state.value =
                    if (user == null) SessionState.LoggedOut else SessionState.LoggedIn(user)
            } catch (error: ApiException) {
                _state.value =
                    SessionState.ConnectionError(error.message ?: "无法连接服务器")
            }
        }
    }

    fun onLoggedIn(user: UserProfile) {
        _state.value = SessionState.LoggedIn(user)
    }

    /** Keeps the home/profile screens in sync after a nickname update. */
    fun updateUser(user: UserProfile) {
        if (_state.value is SessionState.LoggedIn) {
            _state.value = SessionState.LoggedIn(user)
        }
    }

    fun signOut() {
        viewModelScope.launch {
            gateway.signOut()
            _state.value = SessionState.LoggedOut
        }
    }
}