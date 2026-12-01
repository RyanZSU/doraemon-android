package com.doraemon.toolbox.ui.checkin

import com.doraemon.toolbox.data.checkin.CheckinDashboard
import com.doraemon.toolbox.data.checkin.CheckinRecord
import com.doraemon.toolbox.data.checkin.LedgerType
import com.doraemon.toolbox.data.checkin.TodayTask
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
private val DATE_TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.US)
private val WEEKDAYS = listOf("一", "二", "三", "四", "五", "六", "日")

fun formatCheckinDate(date: LocalDate): String =
    "${date.monthValue}月${date.dayOfMonth}日 · 周${WEEKDAYS[date.dayOfWeek.value - 1]}"

fun formatCheckinGroupDate(date: String): String =
    runCatching { formatCheckinDate(LocalDate.parse(date)) }.getOrDefault(date)

fun formatCheckinTime(
    timestamp: Long?,
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    if (timestamp == null || timestamp <= 0L) {
        return "--:--"
    }
    return TIME_FORMAT.format(Instant.ofEpochMilli(timestamp).atZone(zone))
}

fun formatCheckinDateTime(
    timestamp: Long?,
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    if (timestamp == null || timestamp <= 0L) {
        return "时间未知"
    }
    return DATE_TIME_FORMAT.format(Instant.ofEpochMilli(timestamp).atZone(zone))
}

fun formatCheckinRule(pointsPerBlock: Int, minutesPerBlock: Int): String =
    "每 $pointsPerBlock 积分 = $minutesPerBlock 分钟游戏时间"

fun formatAmount(amount: Int): String =
    if (amount > 0) "+$amount 分" else "$amount 分"

fun ledgerTypeLabel(type: String): String = when (type) {
    LedgerType.EARN -> "打卡得分"
    LedgerType.REDEEM -> "兑换游戏时间"
    LedgerType.REVOKE -> "撤销打卡"
    LedgerType.REFUND -> "退回积分"
    else -> "积分变动"
}

data class CheckinGroup(
    val date: String,
    val items: List<CheckinRecord>,
    val totalPoints: Int,
)

/** The task checklist and points for one selected day. */
data class CheckinDayView(
    val date: LocalDate,
    val tasks: List<TodayTask>,
    val done: Int,
    val total: Int,
    val earned: Int,
    val progressPercent: Int,
)

/**
 * Builds the list shown on the check-in tab for [date]. Current enabled tasks
 * come first; check-ins whose task has since been deleted still appear as
 * historical rows so they can be revoked.
 */
fun buildDayView(dashboard: CheckinDashboard, date: LocalDate): CheckinDayView {
    val dateKey = date.toString()
    val checkins = dashboard.history.checkins.filter { it.date == dateKey }
    val byTask = checkins.associateBy { it.taskId }
    val enabledTasks = dashboard.tasks.filter { it.enabled }
    val knownTaskIds = enabledTasks.mapTo(HashSet()) { it.id }
    val rows = buildList {
        enabledTasks.forEach { task ->
            val checkin = byTask[task.id]
            add(
                TodayTask(
                    id = task.id,
                    title = task.title,
                    emoji = task.emoji,
                    points = task.points,
                    done = checkin != null,
                    checkinId = checkin?.id,
                    createdAt = checkin?.createdAt,
                ),
            )
        }
        checkins.asSequence()
            .filter { it.taskId !in knownTaskIds }
            .sortedByDescending { it.createdAt }
            .forEach { record ->
                add(
                    TodayTask(
                        id = record.taskId,
                        title = record.title,
                        emoji = record.emoji,
                        points = record.points,
                        done = true,
                        checkinId = record.id,
                        createdAt = record.createdAt,
                    ),
                )
            }
    }
    val done = rows.count { it.done }
    val total = rows.size
    return CheckinDayView(
        date = date,
        tasks = rows,
        done = done,
        total = total,
        earned = checkins.sumOf { it.points },
        progressPercent = if (total == 0) 0 else ((done.toDouble() / total) * 100).roundToInt(),
    )
}

/**
 * A record was backfilled when it was created on a different calendar day than
 * the day it belongs to. This lets the UI show「补录」instead of a fake time.
 */
fun wasBackfilled(
    date: LocalDate,
    createdAt: Long?,
    zone: ZoneId = ZoneId.systemDefault(),
): Boolean {
    if (createdAt == null || createdAt <= 0L) {
        return false
    }
    return Instant.ofEpochMilli(createdAt).atZone(zone).toLocalDate() != date
}

fun isBackfilled(
    record: CheckinRecord,
    zone: ZoneId = ZoneId.systemDefault(),
): Boolean {
    val date = runCatching { LocalDate.parse(record.date) }.getOrNull() ?: return false
    return wasBackfilled(date, record.createdAt, zone)
}

/** Preserves the input order, which the repository already sorts newest first. */
fun groupCheckins(checkins: List<CheckinRecord>): List<CheckinGroup> {
    val groups = LinkedHashMap<String, MutableList<CheckinRecord>>()
    checkins.forEach { record ->
        val date = record.date.ifBlank { "未知日期" }
        groups.getOrPut(date) { mutableListOf() }.add(record)
    }
    return groups.map { (date, items) ->
        CheckinGroup(
            date = date,
            items = items,
            totalPoints = items.sumOf { it.points },
        )
    }
}