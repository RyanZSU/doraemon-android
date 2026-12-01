package com.doraemon.toolbox.ui.checkin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doraemon.toolbox.data.checkin.CheckinActionResult
import com.doraemon.toolbox.data.checkin.CheckinDashboard
import com.doraemon.toolbox.data.checkin.CheckinGateway
import com.doraemon.toolbox.data.checkin.CheckinSyncStatus
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CheckinUiState(
    val loading: Boolean = true,
    val dashboard: CheckinDashboard? = null,
    val error: String? = null,
    val busy: Boolean = false,
    val syncStatus: CheckinSyncStatus = CheckinSyncStatus.Idle,
    /** The day shown on the check-in tab; past days allow backfill/revoke. */
    val selectedDate: LocalDate? = null,
)

sealed interface CheckinEvent {
    data class Message(val text: String) : CheckinEvent

    data class BackupReady(val json: String) : CheckinEvent
}

class CheckinViewModel(private val gateway: CheckinGateway) : ViewModel() {

    private val _state = MutableStateFlow(CheckinUiState())
    val state: StateFlow<CheckinUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<CheckinEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<CheckinEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            gateway.syncStatus.collectLatest { status ->
                _state.update { it.copy(syncStatus = status) }
            }
        }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update {
                it.copy(loading = it.dashboard == null, error = null)
            }
            try {
                val dashboard = gateway.dashboard()
                _state.update {
                    val selected = it.selectedDate
                        ?.takeIf { date -> !date.isAfter(dashboard.today) }
                        ?: dashboard.today
                    it.copy(
                        loading = false,
                        dashboard = dashboard,
                        selectedDate = selected,
                        error = null,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        loading = false,
                        error = error.message ?: "数据加载失败，请重试",
                    )
                }
            }
        }
    }

    fun selectDate(date: LocalDate) {
        val today = _state.value.dashboard?.today ?: return
        if (date.isAfter(today)) {
            return
        }
        _state.update { it.copy(selectedDate = date) }
    }

    fun previousDay() {
        val current = _state.value.selectedDate ?: return
        _state.update { it.copy(selectedDate = current.minusDays(1)) }
    }

    fun nextDay() {
        val state = _state.value
        val current = state.selectedDate ?: return
        val today = state.dashboard?.today ?: return
        if (current.isBefore(today)) {
            _state.update { it.copy(selectedDate = current.plusDays(1)) }
        }
    }

    fun goToday() {
        val today = _state.value.dashboard?.today ?: return
        _state.update { it.copy(selectedDate = today) }
    }

    fun switchKid(kidId: String) = runAction { gateway.switchKid(kidId) }

    fun checkIn(taskId: String) {
        val dashboard = _state.value.dashboard ?: return
        val date = _state.value.selectedDate ?: dashboard.today
        runAction { gateway.checkIn(taskId, date.toString()) }
    }

    fun revokeCheckIn(checkinId: String) = runAction { gateway.revokeCheckIn(checkinId) }

    fun redeem(minutes: Int) = runAction { gateway.redeem(minutes) }

    fun revokeRedemption(redemptionId: String) =
        runAction { gateway.revokeRedemption(redemptionId) }

    fun createKid(name: String, avatar: String) =
        runAction { gateway.createKid(name, avatar) }

    fun updateKid(kidId: String, name: String, avatar: String) =
        runAction { gateway.updateKid(kidId, name, avatar) }

    fun deleteKid(kidId: String) = runAction { gateway.deleteKid(kidId) }

    fun saveTask(taskId: String?, title: String, points: Int, emoji: String) =
        runAction { gateway.saveTask(taskId, title, points, emoji) }

    fun deleteTask(taskId: String) = runAction { gateway.deleteTask(taskId) }

    fun updateSettings(pointsPerBlock: Int, minutesPerBlock: Int) =
        runAction { gateway.updateSettings(pointsPerBlock, minutesPerBlock) }

    fun importBackup(raw: String) = runAction { gateway.importJson(raw) }

    fun backupNow() {
        if (_state.value.busy) {
            return
        }
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val message = try {
                when (val status = gateway.backupNow()) {
                    is CheckinSyncStatus.Synced -> "已备份到云端"
                    is CheckinSyncStatus.Failed -> "备份失败：${status.message}"
                    else -> null
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                "备份失败：${error.message ?: "请稍后重试"}"
            }
            _state.update { it.copy(busy = false) }
            message?.let { _events.emit(CheckinEvent.Message(it)) }
        }
    }

    fun exportBackup() {
        viewModelScope.launch {
            try {
                _events.emit(CheckinEvent.BackupReady(gateway.exportJson()))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _events.emit(CheckinEvent.Message("导出失败：${error.message ?: "请稍后重试"}"))
            }
        }
    }

    private fun runAction(action: suspend () -> CheckinActionResult) {
        if (_state.value.busy) {
            return
        }
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                val result = action()
                _state.update {
                    val selected = it.selectedDate
                        ?.takeIf { date -> !date.isAfter(result.dashboard.today) }
                        ?: result.dashboard.today
                    it.copy(
                        busy = false,
                        loading = false,
                        dashboard = result.dashboard,
                        selectedDate = selected,
                        error = null,
                    )
                }
                result.message?.let { _events.emit(CheckinEvent.Message(it)) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.update { it.copy(busy = false) }
                _events.emit(
                    CheckinEvent.Message(error.message ?: "操作失败，请重试"),
                )
            }
        }
    }
}