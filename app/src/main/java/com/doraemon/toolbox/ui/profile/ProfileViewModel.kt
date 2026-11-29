package com.doraemon.toolbox.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doraemon.toolbox.data.api.ApiException
import com.doraemon.toolbox.data.auth.AuthGateway
import com.doraemon.toolbox.data.model.UserProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ProfileViewModel(private val gateway: AuthGateway) : ViewModel() {

    data class State(
        val user: UserProfile? = null,
        val error: String? = null,
        val expired: Boolean = false,
        val updating: Boolean = false,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            try {
                _state.value = State(user = gateway.refreshProfile())
            } catch (error: ApiException) {
                if (error.code == 401 || error.code == 403 || error.code == 404) {
                    // The token was revoked, the account was disabled, or the
                    // endpoint disappeared: treat it as an expired session.
                    gateway.signOut()
                    _state.value = State(expired = true)
                } else {
                    _state.value = _state.value.copy(
                        error = error.message ?: "刷新资料失败",
                    )
                }
            }
        }
    }

    fun updateNickname(
        nickname: String,
        onSuccess: (UserProfile) -> Unit,
        onError: (String) -> Unit,
    ) {
        val trimmed = nickname.trim()
        if (trimmed.isEmpty()) {
            onError("昵称不能为空")
            return
        }
        if (trimmed.length > 64) {
            onError("昵称最多 64 个字符")
            return
        }
        if (_state.value.updating) {
            return
        }

        viewModelScope.launch {
            _state.value = _state.value.copy(updating = true, error = null)
            try {
                val user = gateway.updateNickname(trimmed)
                _state.value = _state.value.copy(user = user, updating = false)
                onSuccess(user)
            } catch (error: ApiException) {
                if (error.code == 401 || error.code == 403 || error.code == 404) {
                    gateway.signOut()
                    _state.value = State(expired = true)
                } else {
                    _state.value = _state.value.copy(updating = false)
                    onError(error.message ?: "保存昵称失败")
                }
            }
        }
    }
}