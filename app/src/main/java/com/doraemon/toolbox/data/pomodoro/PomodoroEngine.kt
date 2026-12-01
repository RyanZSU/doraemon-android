package com.doraemon.toolbox.data.pomodoro

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max

/**
 * Pure Pomodoro rules: deadlines, phase transitions, validation and history
 * trimming. No Android or coroutine dependencies, so it is cheap to test.
 */
object PomodoroEngine {

    /** Overdue focus sessions older than this are discarded instead of recorded. */
    const val STALE_OVERDUE_MILLIS = 2L * 60L * 60L * 1000L

    fun minutesForPhase(settings: PomodoroSettings, phase: String): Int = when (phase) {
        PomodoroPhase.SHORT_BREAK -> settings.shortBreakMinutes
        PomodoroPhase.LONG_BREAK -> settings.longBreakMinutes
        else -> settings.focusMinutes
    }

    fun durationMillis(minutes: Int): Long = minutes.coerceAtLeast(1) * 60_000L

    fun remainingMillis(active: ActiveTimer, now: Long): Long =
        if (active.status == PomodoroStatus.RUNNING) {
            (active.endAt - now).coerceAtLeast(0L)
        } else {
            active.remainingMillis.coerceAtLeast(0L)
        }

    fun isDue(active: ActiveTimer, now: Long): Boolean =
        active.status == PomodoroStatus.RUNNING &&
            active.endAt > 0L &&
            now >= active.endAt

    fun overdueMillis(active: ActiveTimer, now: Long): Long =
        if (active.status == PomodoroStatus.RUNNING) {
            (now - active.endAt).coerceAtLeast(0L)
        } else {
            0L
        }

    fun progress(remainingMillis: Long, durationMinutes: Int): Float {
        val total = durationMillis(durationMinutes)
        if (total <= 0L) {
            return 0f
        }
        return (remainingMillis.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    }

    fun start(
        active: ActiveTimer,
        settings: PomodoroSettings,
        now: Long,
        sessionId: String,
    ): ActiveTimer {
        val paused = active.status == PomodoroStatus.PAUSED
        val minutes = if (paused) {
            active.durationMinutes.coerceAtLeast(1)
        } else {
            minutesForPhase(settings, active.phase)
        }
        val remaining = if (paused && active.remainingMillis > 0L) {
            active.remainingMillis
        } else {
            durationMillis(minutes)
        }
        return active.copy(
            status = PomodoroStatus.RUNNING,
            sessionId = sessionId,
            startedAt = now,
            endAt = now + remaining,
            durationMinutes = minutes,
            remainingMillis = remaining,
        )
    }

    fun pause(active: ActiveTimer, now: Long): ActiveTimer {
        val remaining = remainingMillis(active, now)
        return active.copy(
            status = PomodoroStatus.PAUSED,
            endAt = 0L,
            remainingMillis = remaining,
        )
    }

    fun reset(active: ActiveTimer, settings: PomodoroSettings): ActiveTimer {
        val minutes = minutesForPhase(settings, active.phase)
        return active.copy(
            status = PomodoroStatus.IDLE,
            sessionId = "",
            startedAt = 0L,
            endAt = 0L,
            durationMinutes = minutes,
            remainingMillis = durationMillis(minutes),
            label = if (active.phase == PomodoroPhase.FOCUS) active.label else "",
        )
    }

    fun idle(
        phase: String,
        minutes: Int,
        completedInCycle: Int,
        label: String = "",
    ): ActiveTimer = ActiveTimer(
        phase = phase,
        status = PomodoroStatus.IDLE,
        durationMinutes = minutes,
        remainingMillis = durationMillis(minutes),
        completedInCycle = completedInCycle,
        label = label,
    )

    fun running(
        phase: String,
        minutes: Int,
        completedInCycle: Int,
        now: Long,
        sessionId: String,
        label: String = "",
    ): ActiveTimer = ActiveTimer(
        phase = phase,
        status = PomodoroStatus.RUNNING,
        sessionId = sessionId,
        startedAt = now,
        endAt = now + durationMillis(minutes),
        durationMinutes = minutes,
        remainingMillis = durationMillis(minutes),
        completedInCycle = completedInCycle,
        label = label,
    )

    /** The break that follows a completed focus, using the updated cycle count. */
    fun breakAfterFocus(settings: PomodoroSettings, completedInCycle: Int): String =
        if (completedInCycle >= settings.longBreakInterval) {
            PomodoroPhase.LONG_BREAK
        } else {
            PomodoroPhase.SHORT_BREAK
        }

    /** A long break closes the cycle; a short break keeps the focus count. */
    fun countAfterBreak(phase: String, completedInCycle: Int): Int =
        if (phase == PomodoroPhase.LONG_BREAK) 0 else completedInCycle

    fun nextBreakActive(
        settings: PomodoroSettings,
        phase: String,
        completedInCycle: Int,
        autoStart: Boolean,
        now: Long,
        sessionId: String,
    ): ActiveTimer {
        val minutes = minutesForPhase(settings, phase)
        return if (autoStart) {
            running(phase, minutes, completedInCycle, now, sessionId)
        } else {
            idle(phase, minutes, completedInCycle)
        }
    }

    fun nextFocusActive(
        settings: PomodoroSettings,
        completedInCycle: Int,
        autoStart: Boolean,
        now: Long,
        sessionId: String,
    ): ActiveTimer {
        val minutes = settings.focusMinutes
        return if (autoStart) {
            running(PomodoroPhase.FOCUS, minutes, completedInCycle, now, sessionId)
        } else {
            idle(PomodoroPhase.FOCUS, minutes, completedInCycle)
        }
    }

    fun validateSettings(settings: PomodoroSettings): String? = when {
        settings.focusMinutes !in
            PomodoroDefaults.FOCUS_MINUTES_RANGE_START..PomodoroDefaults.FOCUS_MINUTES_RANGE_END ->
            "专注时长请填 1-180 分钟"

        settings.shortBreakMinutes !in
            PomodoroDefaults.BREAK_MINUTES_RANGE_START..PomodoroDefaults.BREAK_MINUTES_RANGE_END ->
            "短休息请填 1-60 分钟"

        settings.longBreakMinutes !in
            PomodoroDefaults.BREAK_MINUTES_RANGE_START..PomodoroDefaults.BREAK_MINUTES_RANGE_END ->
            "长休息请填 1-60 分钟"

        settings.longBreakInterval !in
            PomodoroDefaults.INTERVAL_RANGE_START..PomodoroDefaults.INTERVAL_RANGE_END ->
            "长休息间隔请填 1-12 个专注"

        else -> null
    }

    fun normalizeSettings(settings: PomodoroSettings): PomodoroSettings =
        settings.copy(
            focusMinutes = settings.focusMinutes.coerceIn(
                PomodoroDefaults.FOCUS_MINUTES_RANGE_START,
                PomodoroDefaults.FOCUS_MINUTES_RANGE_END,
            ),
            shortBreakMinutes = settings.shortBreakMinutes.coerceIn(
                PomodoroDefaults.BREAK_MINUTES_RANGE_START,
                PomodoroDefaults.BREAK_MINUTES_RANGE_END,
            ),
            longBreakMinutes = settings.longBreakMinutes.coerceIn(
                PomodoroDefaults.BREAK_MINUTES_RANGE_START,
                PomodoroDefaults.BREAK_MINUTES_RANGE_END,
            ),
            longBreakInterval = settings.longBreakInterval.coerceIn(
                PomodoroDefaults.INTERVAL_RANGE_START,
                PomodoroDefaults.INTERVAL_RANGE_END,
            ),
        )

    fun clampLabel(raw: String): String =
        raw.replace('\n', ' ').trim().take(PomodoroDefaults.MAX_LABEL_LENGTH)

    fun normalizeActive(
        active: ActiveTimer,
        settings: PomodoroSettings,
        now: Long,
    ): ActiveTimer {
        val phase = if (active.phase == PomodoroPhase.SHORT_BREAK ||
            active.phase == PomodoroPhase.LONG_BREAK ||
            active.phase == PomodoroPhase.FOCUS
        ) {
            active.phase
        } else {
            PomodoroPhase.FOCUS
        }
        val status = if (active.status == PomodoroStatus.RUNNING ||
            active.status == PomodoroStatus.PAUSED ||
            active.status == PomodoroStatus.IDLE
        ) {
            active.status
        } else {
            PomodoroStatus.IDLE
        }
        val minutes = if (active.durationMinutes > 0) {
            active.durationMinutes.coerceAtMost(PomodoroDefaults.FOCUS_MINUTES_RANGE_END)
        } else {
            minutesForPhase(settings, phase)
        }
        val completed = active.completedInCycle.coerceIn(
            0,
            max(settings.longBreakInterval, 1),
        )
        val label = clampLabel(active.label)

        if (status == PomodoroStatus.RUNNING && active.endAt <= 0L) {
            return idle(phase, minutes, completed, label).copy(
                remainingMillis = active.remainingMillis.coerceIn(
                    0L,
                    durationMillis(minutes),
                ),
            )
        }
        return when (status) {
            PomodoroStatus.RUNNING -> active.copy(
                phase = phase,
                durationMinutes = minutes,
                completedInCycle = completed,
                label = label,
                remainingMillis = (active.endAt - now).coerceAtLeast(0L),
            )

            PomodoroStatus.PAUSED -> active.copy(
                phase = phase,
                status = PomodoroStatus.PAUSED,
                endAt = 0L,
                durationMinutes = minutes,
                remainingMillis = active.remainingMillis.coerceIn(
                    0L,
                    durationMillis(minutes),
                ),
                completedInCycle = completed,
                label = label,
            )

            else -> idle(phase, minutes, completed, label)
        }
    }

    fun normalizeSessions(
        sessions: List<FocusSession>,
        now: Long,
    ): List<FocusSession> {
        val cutoff = now - PomodoroDefaults.MAX_SESSION_AGE_DAYS * 24L * 60L * 60L * 1000L
        return sessions
            .filter { it.id.isNotBlank() && it.completedAt > 0L && it.completedAt >= cutoff }
            .sortedByDescending { it.completedAt }
            .distinctBy { it.id }
            .take(PomodoroDefaults.MAX_LOCAL_SESSIONS)
    }

    fun todayStats(
        sessions: List<FocusSession>,
        today: LocalDate,
        zone: ZoneId,
    ): PomodoroTodayStats {
        val todaySessions = sessions.filter { session ->
            runCatching {
                LocalDate.ofInstant(Instant.ofEpochMilli(session.completedAt), zone) == today
            }.getOrDefault(false)
        }
        return PomodoroTodayStats(
            count = todaySessions.size,
            minutes = todaySessions.sumOf { it.durationMinutes },
        )
    }

    fun phaseLabel(phase: String): String = when (phase) {
        PomodoroPhase.SHORT_BREAK -> "短休息"
        PomodoroPhase.LONG_BREAK -> "长休息"
        else -> "专注"
    }
}