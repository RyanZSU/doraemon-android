package com.doraemon.toolbox.ui.checkin

import com.doraemon.toolbox.data.checkin.CheckinDashboard
import com.doraemon.toolbox.data.checkin.CheckinHistory
import com.doraemon.toolbox.data.checkin.CheckinKid
import com.doraemon.toolbox.data.checkin.CheckinRecord
import com.doraemon.toolbox.data.checkin.CheckinSettings
import com.doraemon.toolbox.data.checkin.CheckinSummary
import com.doraemon.toolbox.data.checkin.CheckinTask
import com.doraemon.toolbox.data.checkin.LedgerType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckinFormatTest {

    private val time = Instant.parse("2026-11-30T08:05:00Z").toEpochMilli()

    @Test
    fun `formats the day with a Chinese weekday`() {
        assertEquals("11月30日 · 周一", formatCheckinDate(LocalDate.of(2026, 11, 30)))
        assertEquals("1月1日 · 周四", formatCheckinDate(LocalDate.of(2026, 1, 1)))
    }

    @Test
    fun `formats times in the given zone`() {
        assertEquals("08:05", formatCheckinTime(time, ZoneOffset.UTC))
        assertEquals("11-30 08:05", formatCheckinDateTime(time, ZoneOffset.UTC))
        assertEquals("--:--", formatCheckinTime(null, ZoneOffset.UTC))
        assertEquals("时间未知", formatCheckinDateTime(0L, ZoneOffset.UTC))
    }

    @Test
    fun `formats amounts and ledger types`() {
        assertEquals("+5 分", formatAmount(5))
        assertEquals("-3 分", formatAmount(-3))
        assertEquals("打卡得分", ledgerTypeLabel(LedgerType.EARN))
        assertEquals("兑换游戏时间", ledgerTypeLabel(LedgerType.REDEEM))
        assertEquals("撤销打卡", ledgerTypeLabel(LedgerType.REVOKE))
        assertEquals("退回积分", ledgerTypeLabel(LedgerType.REFUND))
    }

    @Test
    fun `groups check-ins by date keeping the input order`() {
        val records = listOf(
            CheckinRecord("1", "2026-11-30", "t1", "读书", "📖", 5, 3L),
            CheckinRecord("2", "2026-11-30", "t2", "运动", "⚽", 8, 2L),
            CheckinRecord("3", "2026-11-29", "t1", "读书", "📖", 5, 1L),
        )

        val groups = groupCheckins(records)

        assertEquals(2, groups.size)
        assertEquals("2026-11-30", groups[0].date)
        assertEquals(13, groups[0].totalPoints)
        assertEquals(2, groups[0].items.size)
        assertEquals("11月30日 · 周一", formatCheckinGroupDate(groups[0].date))
        assertEquals("2026-11-29", groups[1].date)
    }

    private val todayCheckin = CheckinRecord(
        id = "ci-1",
        date = "2026-11-30",
        taskId = "task-1",
        title = "读书",
        emoji = "📖",
        points = 5,
        createdAt = Instant.parse("2026-11-30T08:00:00Z").toEpochMilli(),
    )
    private val pastCheckin = CheckinRecord(
        id = "ci-2",
        date = "2026-11-29",
        taskId = "task-2",
        title = "运动",
        emoji = "⚽",
        points = 8,
        createdAt = Instant.parse("2026-11-30T09:00:00Z").toEpochMilli(),
    )
    private val deletedTaskCheckin = CheckinRecord(
        id = "ci-3",
        date = "2026-11-29",
        taskId = "task-old",
        title = "旧任务",
        emoji = "🧹",
        points = 4,
        createdAt = Instant.parse("2026-11-29T10:00:00Z").toEpochMilli(),
    )

    private fun dayDashboard(): CheckinDashboard = CheckinDashboard(
        kid = CheckinKid("kid-1", "宝贝", "🐻", "#FF8A3D", 1L),
        kids = emptyList(),
        summary = CheckinSummary(
            balance = 0,
            totalEarned = 0,
            totalSpent = 0,
            todayEarned = 0,
            todayDone = 0,
            todayTotal = 0,
            progressPercent = 0,
            streakDays = 0,
            totalCheckins = 0,
            redeemedMinutes = 0,
            todayRedeemedMinutes = 0,
        ),
        todayTasks = emptyList(),
        tasks = listOf(
            CheckinTask("task-1", "读书", 5, "📖", true, 1L),
            CheckinTask("task-2", "运动", 8, "⚽", true, 1L),
        ),
        settings = CheckinSettings(),
        history = CheckinHistory(
            checkins = listOf(todayCheckin, pastCheckin, deletedTaskCheckin),
        ),
        today = LocalDate.of(2026, 11, 30),
    )

    @Test
    fun `builds today's checklist and earned points`() {
        val day = buildDayView(dayDashboard(), LocalDate.of(2026, 11, 30))

        assertEquals(listOf("task-1", "task-2"), day.tasks.map { it.id })
        assertEquals(2, day.total)
        assertEquals(1, day.done)
        assertEquals(5, day.earned)
        assertEquals(50, day.progressPercent)
        assertTrue(day.tasks[0].done)
        assertFalse(day.tasks[1].done)
    }

    @Test
    fun `past day includes deleted tasks with their historical check-in`() {
        val day = buildDayView(dayDashboard(), LocalDate.of(2026, 11, 29))

        assertEquals(3, day.total)
        assertEquals(2, day.done)
        assertEquals(12, day.earned)
        assertEquals(67, day.progressPercent)
        val deleted = day.tasks.first { it.id == "task-old" }
        assertTrue(deleted.done)
        assertEquals("旧任务", deleted.title)
        assertEquals("ci-3", deleted.checkinId)
    }

    @Test
    fun `detects a check-in recorded on a different day`() {
        assertTrue(isBackfilled(pastCheckin, ZoneOffset.UTC))
        assertFalse(isBackfilled(todayCheckin, ZoneOffset.UTC))
        assertTrue(
            wasBackfilled(
                LocalDate.of(2026, 11, 29),
                pastCheckin.createdAt,
                ZoneOffset.UTC,
            ),
        )
        assertFalse(
            wasBackfilled(
                LocalDate.of(2026, 11, 30),
                todayCheckin.createdAt,
                ZoneOffset.UTC,
            ),
        )
    }
}