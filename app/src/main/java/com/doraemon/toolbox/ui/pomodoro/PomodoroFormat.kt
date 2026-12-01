package com.doraemon.toolbox.ui.pomodoro

import com.doraemon.toolbox.data.pomodoro.PomodoroSyncStatus
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SESSION_TIME_FORMAT =
    DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.US)

/** Rounds up so a fresh 25-minute phase starts at 25:00, not 24:59. */
fun formatPomodoroClock(remainingMillis: Long): String {
    val totalSeconds = (remainingMillis.coerceAtLeast(0L) + 999L) / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}

fun formatPomodoroTime(
    timestamp: Long?,
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    if (timestamp == null || timestamp <= 0L) {
        return "--"
    }
    return SESSION_TIME_FORMAT.format(
        Instant.ofEpochMilli(timestamp).atZone(zone),
    )
}

fun formatPomodoroDuration(minutes: Int): String = "$minutes 分钟"

fun formatPomodoroSyncStatus(status: PomodoroSyncStatus): String = when (status) {
    PomodoroSyncStatus.Idle -> "云端备份：等待同步"
    PomodoroSyncStatus.Syncing -> "云端备份：上传中…"
    is PomodoroSyncStatus.Synced ->
        "云端备份：已同步 ${formatPomodoroTime(status.at)}"
    is PomodoroSyncStatus.Failed -> "云端备份失败：${status.message}"
}