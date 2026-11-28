package com.doraemon.toolbox.ui.attendance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doraemon.toolbox.data.api.ApiException
import com.doraemon.toolbox.data.attendance.AttendanceGateway
import com.doraemon.toolbox.data.model.AttendanceMonth
import java.time.YearMonth
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AttendanceUiState(
    val month: YearMonth = YearMonth.now(),
    val data: AttendanceMonth? = null,
    /** No data at all to show yet (no cache and the request is still running). */
    val loading: Boolean = true,
    /** Cached data is on screen while the network refresh runs. */
    val refreshing: Boolean = false,
    val saving: Boolean = false,
    val error: String? = null,
)

class AttendanceViewModel(
    private val gateway: AttendanceGateway,
    private val onSessionExpired: () -> Unit = {},
    initialMonth: YearMonth = YearMonth.now(),
) : ViewModel() {

    private val _state = MutableStateFlow(AttendanceUiState(month = initialMonth))
    val state: StateFlow<AttendanceUiState> = _state.asStateFlow()

    private var loadJob: Job? = null

    init {
        load(_state.value.month)
    }

    fun previousMonth() {
        load(_state.value.month.minusMonths(1))
    }

    fun nextMonth() {
        load(_state.value.month.plusMonths(1))
    }

    fun showCurrentMonth() {
        load(YearMonth.now())
    }

    fun reload() {
        load(_state.value.month)
    }

    fun setStatus(date: String, status: String) {
        if (_state.value.saving) {
            return
        }
        startSave {
            gateway.setDay(date, status)
        }
    }

    fun resetDay(date: String) {
        if (_state.value.saving) {
            return
        }
        startSave {
            gateway.resetDay(date)
        }
    }

    private fun startSave(action: suspend () -> AttendanceMonth) {
        // A cached month may still be refreshing. That older GET must not
        // overwrite the newer save response, so cancel it first.
        loadJob?.cancel()
        viewModelScope.launch {
            _state.value = _state.value.copy(
                saving = true,
                refreshing = false,
                error = null,
            )
            try {
                val data = action()
                _state.value = _state.value.copy(
                    data = if (data.month == _state.value.month.toString()) data else _state.value.data,
                    saving = false,
                    refreshing = false,
                )
            } catch (error: ApiException) {
                handleFailure(error)
            }
        }
    }

    private fun load(month: YearMonth) {
        val previous = _state.value
        val keepCurrent = previous.month == month && previous.data != null
        _state.value = previous.copy(
            month = month,
            data = if (keepCurrent) previous.data else null,
            loading = !keepCurrent,
            refreshing = keepCurrent,
            saving = false,
            error = null,
        )

        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            // Show whatever is cached first so a slow backend does not hide data.
            val cached = runCatching {
                gateway.cachedMonth(month.toString())
            }.getOrNull()
            if (_state.value.month != month) {
                return@launch
            }
            if (cached != null) {
                _state.value = _state.value.copy(
                    data = cached,
                    loading = false,
                    refreshing = true,
                )
            }

            try {
                val data = gateway.month(month.toString())
                if (_state.value.month == month) {
                    _state.value = _state.value.copy(
                        data = data,
                        loading = false,
                        refreshing = false,
                    )
                }
            } catch (error: ApiException) {
                if (isSessionExpired(error)) {
                    onSessionExpired()
                } else if (_state.value.month == month) {
                    val hasData = _state.value.data != null
                    _state.value = _state.value.copy(
                        loading = false,
                        refreshing = false,
                        error = if (hasData) {
                            "${error.message ?: "更新失败"}（当前显示本地缓存）"
                        } else {
                            error.message ?: "加载失败，请稍后重试"
                        },
                    )
                }
            }
        }
    }

    private fun handleFailure(error: ApiException) {
        if (isSessionExpired(error)) {
            onSessionExpired()
            return
        }
        _state.value = _state.value.copy(
            saving = false,
            refreshing = false,
            error = error.message ?: "保存失败，请稍后重试",
        )
    }

    private fun isSessionExpired(error: ApiException): Boolean =
        error.code == 401 || error.code == 403
}