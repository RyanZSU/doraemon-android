package com.doraemon.toolbox.ui.checkin

import com.doraemon.toolbox.data.checkin.CheckinRecord
import com.doraemon.toolbox.data.checkin.LedgerType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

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