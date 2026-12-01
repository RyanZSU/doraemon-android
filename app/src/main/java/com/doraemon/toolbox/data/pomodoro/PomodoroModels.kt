package com.doraemon.toolbox.data.pomodoro

import kotlinx.serialization.Serializable

object PomodoroPhase {
    const val FOCUS = "focus"
    const val SHORT_BREAK = "short_break"
    const val LONG_BREAK = "long_break"
}

object PomodoroStatus {
    const val IDLE = "idle"
    const val RUNNING = "running"
    const val PAUSED = "paused"
}

object PomodoroDefaults {
    const val FOCUS_MINUTES = 25
    const val SHORT_BREAK_MINUTES = 5
    const val LONG_BREAK_MINUTES = 15
    const val LONG_BREAK_INTERVAL = 4
    const val MAX_LABEL_LENGTH = 40
    const val MAX_LOCAL_SESSIONS = 500
    const val MAX_SESSION_AGE_DAYS = 180L

    // The active phase keeps its frozen duration even if settings change.
    const val FOCUS_MINUTES_RANGE_START = 1
    const val FOCUS_MINUTES_RANGE_END = 180
    const val BREAK_MINUTES_RANGE_START = 1
    const val BREAK_MINUTES_RANGE_END = 60
    const val INTERVAL_RANGE_START = 1
    const val INTERVAL_RANGE_END = 12
}

@Serializable
data class PomodoroSettings(
    val focusMinutes: Int = PomodoroDefaults.FOCUS_MINUTES,
    val shortBreakMinutes: Int = PomodoroDefaults.SHORT_BREAK_MINUTES,
    val longBreakMinutes: Int = PomodoroDefaults.LONG_BREAK_MINUTES,
    val longBreakInterval: Int = PomodoroDefaults.LONG_BREAK_INTERVAL,
    val autoStartBreaks: Boolean = true,
    val autoStartFocus: Boolean = false,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
)

@Serializable
data class FocusSession(
    val id: String = "",
    val startedAt: Long = 0L,
    val completedAt: Long = 0L,
    val durationMinutes: Int = 0,
    val label: String = "",
)

@Serializable
data class ActiveTimer(
    val phase: String = PomodoroPhase.FOCUS,
    val status: String = PomodoroStatus.IDLE,
    val sessionId: String = "",
    val startedAt: Long = 0L,
    val endAt: Long = 0L,
    /** Frozen planned duration of this phase. */
    val durationMinutes: Int = PomodoroDefaults.FOCUS_MINUTES,
    /** Authoritative while paused/idle; running time is derived from endAt. */
    val remainingMillis: Long = PomodoroDefaults.FOCUS_MINUTES * 60_000L,
    val completedInCycle: Int = 0,
    val label: String = "",
)

@Serializable
data class PomodoroData(
    val settings: PomodoroSettings = PomodoroSettings(),
    val sessions: List<FocusSession> = emptyList(),
    val active: ActiveTimer = ActiveTimer(),
    /** Local clock of the last settings edit; used to merge a pending restore. */
    val settingsUpdatedAt: Long = 0L,
)

@Serializable
data class StoredPomodoro(
    val data: PomodoroData = PomodoroData(),
    val pendingRemoteRestore: Boolean = false,
)

/** The only part uploaded to `/api/pomodoro`; the active countdown stays local. */
@Serializable
data class PomodoroBackupPayload(
    val settings: PomodoroSettings = PomodoroSettings(),
    val sessions: List<FocusSession> = emptyList(),
    val settingsUpdatedAt: Long = 0L,
)

@Serializable
data class PomodoroRemoteSnapshot(
    val exists: Boolean = false,
    val data: PomodoroBackupPayload? = null,
    val updatedAt: String? = null,
)

@Serializable
data class SavePomodoroBackupRequest(
    val data: PomodoroBackupPayload,
    val exportedAt: Long,
)

@Serializable
data class SavePomodoroBackupResult(
    val updatedAt: String,
)

data class PomodoroTodayStats(
    val count: Int = 0,
    val minutes: Int = 0,
)

data class PomodoroDashboard(
    val settings: PomodoroSettings,
    val sessions: List<FocusSession>,
    val active: ActiveTimer,
    val today: PomodoroTodayStats,
)

sealed interface PomodoroSyncStatus {
    data object Idle : PomodoroSyncStatus
    data object Syncing : PomodoroSyncStatus
    data class Synced(val at: Long) : PomodoroSyncStatus
    data class Failed(val message: String) : PomodoroSyncStatus
}

sealed interface PomodoroEvent {
    data class Message(val text: String) : PomodoroEvent
}