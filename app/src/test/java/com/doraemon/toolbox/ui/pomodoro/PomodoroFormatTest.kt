package com.doraemon.toolbox.ui.pomodoro

import com.doraemon.toolbox.data.pomodoro.PomodoroSyncStatus
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class PomodoroFormatTest {

    @Test
    fun `formats a countdown with rounding up`() {
        assertEquals("25:00", formatPomodoroClock(25 * 60_000L))
        assertEquals("24:59", formatPomodoroClock(24 * 60_000L + 59_000L))
        assertEquals("00:01", formatPomodoroClock(1L))
        assertEquals("00:00", formatPomodoroClock(0L))
        assertEquals("120:00", formatPomodoroClock(120 * 60_000L))
    }

    @Test
    fun `formats a session timestamp`() {
        val timestamp = Instant.parse("2026-12-01T08:05:00Z").toEpochMilli()
        assertEquals("12-01 08:05", formatPomodoroTime(timestamp, ZoneOffset.UTC))
        assertEquals("--", formatPomodoroTime(null, ZoneOffset.UTC))
    }

    @Test
    fun `formats duration and sync status`() {
        assertEquals("25 分钟", formatPomodoroDuration(25))
        assertEquals(
            "云端备份：上传中…",
            formatPomodoroSyncStatus(PomodoroSyncStatus.Syncing),
        )
        assertEquals(
            "云端备份失败：网络错误",
            formatPomodoroSyncStatus(PomodoroSyncStatus.Failed("网络错误")),
        )
    }
}