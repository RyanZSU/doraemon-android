package com.doraemon.toolbox.data.pomodoro

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PomodoroEngineTest {

    private val settings = PomodoroSettings()
    private val now = Instant.parse("2026-12-01T08:00:00Z").toEpochMilli()
    private val minute = 60_000L

    @Test
    fun `start uses the current phase duration and a new deadline`() {
        val active = PomodoroEngine.idle(PomodoroPhase.FOCUS, 25, 0)
        val started = PomodoroEngine.start(active, settings, now, "session-1")

        assertEquals(PomodoroStatus.RUNNING, started.status)
        assertEquals("session-1", started.sessionId)
        assertEquals(now, started.startedAt)
        assertEquals(now + 25 * minute, started.endAt)
        assertEquals(25, started.durationMinutes)
        assertEquals(25 * minute, PomodoroEngine.remainingMillis(started, now))
        assertEquals(
            20 * minute,
            PomodoroEngine.remainingMillis(started, now + 5 * minute),
        )
    }

    @Test
    fun `pause keeps the remaining time and resume shifts the deadline`() {
        val running = PomodoroEngine.start(
            PomodoroEngine.idle(PomodoroPhase.FOCUS, 25, 0),
            settings,
            now,
            "session-1",
        )
        val paused = PomodoroEngine.pause(running, now + 5 * minute)

        assertEquals(PomodoroStatus.PAUSED, paused.status)
        assertEquals(0L, paused.endAt)
        assertEquals(20 * minute, paused.remainingMillis)

        val resumed = PomodoroEngine.start(paused, settings, now + 10 * minute, "session-2")
        assertEquals(PomodoroStatus.RUNNING, resumed.status)
        assertEquals("session-2", resumed.sessionId)
        assertEquals(now + 10 * minute + 20 * minute, resumed.endAt)
        assertEquals(25, resumed.durationMinutes)
    }

    @Test
    fun `due detection clamps overdue remaining to zero`() {
        val running = PomodoroEngine.start(
            PomodoroEngine.idle(PomodoroPhase.FOCUS, 5, 0),
            settings,
            now,
            "session-1",
        )

        assertFalse(PomodoroEngine.isDue(running, now))
        assertTrue(PomodoroEngine.isDue(running, running.endAt))
        assertEquals(0L, PomodoroEngine.remainingMillis(running, running.endAt + minute))
        assertEquals(
            minute,
            PomodoroEngine.overdueMillis(running, running.endAt + minute),
        )
    }

    @Test
    fun `reset restores the current phase and keeps focus labels`() {
        val focus = ActiveTimer(
            phase = PomodoroPhase.FOCUS,
            status = PomodoroStatus.RUNNING,
            sessionId = "s",
            startedAt = now,
            endAt = now + minute,
            durationMinutes = 25,
            remainingMillis = minute,
            label = "写周报",
        )
        val resetFocus = PomodoroEngine.reset(focus, settings)
        assertEquals(PomodoroStatus.IDLE, resetFocus.status)
        assertEquals(25 * minute, resetFocus.remainingMillis)
        assertEquals("写周报", resetFocus.label)

        val breakActive = ActiveTimer(
            phase = PomodoroPhase.SHORT_BREAK,
            status = PomodoroStatus.RUNNING,
            durationMinutes = 5,
            label = "不该保留",
        )
        val resetBreak = PomodoroEngine.reset(breakActive, settings)
        assertEquals(5, resetBreak.durationMinutes)
        assertEquals("", resetBreak.label)
    }

    @Test
    fun `long break is chosen on the configured interval`() {
        assertEquals(
            PomodoroPhase.SHORT_BREAK,
            PomodoroEngine.breakAfterFocus(settings, 3),
        )
        assertEquals(
            PomodoroPhase.LONG_BREAK,
            PomodoroEngine.breakAfterFocus(settings, 4),
        )
        assertEquals(
            PomodoroPhase.LONG_BREAK,
            PomodoroEngine.breakAfterFocus(settings.copy(longBreakInterval = 2), 2),
        )
    }

    @Test
    fun `long break resets the cycle and short break keeps it`() {
        assertEquals(0, PomodoroEngine.countAfterBreak(PomodoroPhase.LONG_BREAK, 4))
        assertEquals(3, PomodoroEngine.countAfterBreak(PomodoroPhase.SHORT_BREAK, 3))
    }

    @Test
    fun `next break and focus phases respect auto-start`() {
        val autoBreak = PomodoroEngine.nextBreakActive(
            settings,
            PomodoroPhase.SHORT_BREAK,
            1,
            autoStart = true,
            now = now,
            sessionId = "s1",
        )
        assertEquals(PomodoroStatus.RUNNING, autoBreak.status)
        assertEquals(now + 5 * minute, autoBreak.endAt)
        assertEquals(1, autoBreak.completedInCycle)

        val idleBreak = PomodoroEngine.nextBreakActive(
            settings,
            PomodoroPhase.SHORT_BREAK,
            1,
            autoStart = false,
            now = now,
            sessionId = "s1",
        )
        assertEquals(PomodoroStatus.IDLE, idleBreak.status)
        assertEquals(5 * minute, idleBreak.remainingMillis)

        val autoFocus = PomodoroEngine.nextFocusActive(
            settings,
            completedInCycle = 0,
            autoStart = true,
            now = now,
            sessionId = "s2",
        )
        assertEquals(PomodoroStatus.RUNNING, autoFocus.status)
        assertEquals(now + 25 * minute, autoFocus.endAt)
    }

    @Test
    fun `settings validation rejects out of range values`() {
        assertNull(PomodoroEngine.validateSettings(settings))
        assertEquals(
            "专注时长请填 1-180 分钟",
            PomodoroEngine.validateSettings(settings.copy(focusMinutes = 0)),
        )
        assertEquals(
            "短休息请填 1-60 分钟",
            PomodoroEngine.validateSettings(settings.copy(shortBreakMinutes = 61)),
        )
        assertEquals(
            "长休息请填 1-60 分钟",
            PomodoroEngine.validateSettings(settings.copy(longBreakMinutes = 0)),
        )
        assertEquals(
            "长休息间隔请填 1-12 个专注",
            PomodoroEngine.validateSettings(settings.copy(longBreakInterval = 13)),
        )
    }

    @Test
    fun `normalization clamps settings active state and labels`() {
        val normalized = PomodoroEngine.normalizeSettings(
            settings.copy(
                focusMinutes = 999,
                shortBreakMinutes = 0,
                longBreakMinutes = 999,
                longBreakInterval = 99,
            ),
        )
        assertEquals(180, normalized.focusMinutes)
        assertEquals(1, normalized.shortBreakMinutes)
        assertEquals(60, normalized.longBreakMinutes)
        assertEquals(12, normalized.longBreakInterval)

        val running = ActiveTimer(
            phase = "weird",
            status = PomodoroStatus.RUNNING,
            endAt = now + 10 * minute,
            durationMinutes = 30,
            completedInCycle = 99,
            label = "  a\nb  ",
        )
        val active = PomodoroEngine.normalizeActive(running, settings, now)
        assertEquals(PomodoroPhase.FOCUS, active.phase)
        assertEquals(4, active.completedInCycle)
        assertEquals("a b", active.label)
        assertEquals(10 * minute, active.remainingMillis)

        val broken = running.copy(endAt = 0L, remainingMillis = 0L)
        val idle = PomodoroEngine.normalizeActive(broken, settings, now)
        assertEquals(PomodoroStatus.IDLE, idle.status)
    }

    @Test
    fun `history keeps recent unique sessions within the limit`() {
        val old = now - 181 * 24 * 60 * minute
        val sessions = listOf(
            FocusSession("a", 0, now - 1_000, 25),
            FocusSession("b", 0, now - 2_000, 25),
            FocusSession("c", 0, old, 25),
            FocusSession("a", 0, now - 500, 30),
        )

        val normalized = PomodoroEngine.normalizeSessions(sessions, now)

        assertEquals(listOf("a", "b"), normalized.map { it.id })
        assertEquals(30, normalized.first().durationMinutes)

        val many = (1..600).map { index ->
            FocusSession("s$index", 0, now - index * 1000L, 25)
        }
        assertEquals(
            PomodoroDefaults.MAX_LOCAL_SESSIONS,
            PomodoroEngine.normalizeSessions(many, now).size,
        )
    }

    @Test
    fun `today stats only count sessions on the local day`() {
        val today = LocalDate.of(2026, 12, 1)
        val sessions = listOf(
            FocusSession(
                "a",
                completedAt = Instant.parse("2026-12-01T00:30:00Z").toEpochMilli(),
                durationMinutes = 25,
            ),
            FocusSession(
                "b",
                completedAt = Instant.parse("2026-12-01T06:30:00Z").toEpochMilli(),
                durationMinutes = 15,
            ),
            FocusSession(
                "c",
                completedAt = Instant.parse("2026-11-30T23:30:00Z").toEpochMilli(),
                durationMinutes = 25,
            ),
        )

        val stats = PomodoroEngine.todayStats(sessions, today, ZoneOffset.UTC)

        assertEquals(2, stats.count)
        assertEquals(40, stats.minutes)
    }
}