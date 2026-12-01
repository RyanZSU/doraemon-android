package com.doraemon.toolbox.ui.pomodoro

import androidx.lifecycle.ViewModel
import com.doraemon.toolbox.data.pomodoro.PomodoroController
import com.doraemon.toolbox.data.pomodoro.PomodoroEvent
import com.doraemon.toolbox.data.pomodoro.PomodoroSettings
import com.doraemon.toolbox.data.pomodoro.PomodoroUiState
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Thin adapter over the app-scoped [PomodoroController] so the timer keeps
 * running when this navigation entry is destroyed.
 */
class PomodoroViewModel(
    private val controller: PomodoroController,
    userId: String?,
) : ViewModel() {

    val state: StateFlow<PomodoroUiState> = controller.state
    val events: SharedFlow<PomodoroEvent> = controller.events

    init {
        controller.ensureLoaded(userId)
    }

    fun onVisible() = controller.onUiVisible()

    fun onHidden() = controller.onUiHidden()

    fun refresh() = controller.refresh()

    fun start() = controller.start()

    fun pause() = controller.pause()

    fun reset() = controller.reset()

    fun skipBreak() = controller.skipBreak()

    fun setLabel(label: String) = controller.setLabel(label)

    fun updateSettings(settings: PomodoroSettings) =
        controller.updateSettings(settings)

    fun backupNow() {
        // The controller exposes sync status; triggering a manual backup is a
        // controller concern so it can share the repository's sync mutex.
        controller.requestBackup()
    }

    fun clearNotice() = controller.clearNotice()
}