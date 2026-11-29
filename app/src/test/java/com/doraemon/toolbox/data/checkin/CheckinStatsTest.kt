package com.doraemon.toolbox.data.checkin

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class CheckinStatsTest {

    private val today: LocalDate = LocalDate.of(2026, 11, 30)

    private fun record(date: String): CheckinRecord = CheckinRecord(
        id = "ci-$date",
        date = date,
        taskId = "task-1",
        title = "读书",
        emoji = "📖",
        points = 5,
        createdAt = 1L,
    )

    @Test
    fun `counts today and the preceding consecutive days`() {
        val checkins = listOf(
            record("2026-11-30"),
            record("2026-11-29"),
            record("2026-11-27"),
        )

        assertEquals(2, calculateStreak(checkins, today))
    }

    @Test
    fun `keeps yesterday's streak until today's first check-in`() {
        val checkins = listOf(
            record("2026-11-29"),
            record("2026-11-28"),
        )

        assertEquals(2, calculateStreak(checkins, today))
    }

    @Test
    fun `ignores duplicate days and malformed dates`() {
        val checkins = listOf(
            record("2026-11-30"),
            record("2026-11-30"),
            record("not-a-date"),
        )

        assertEquals(1, calculateStreak(checkins, today))
    }

    @Test
    fun `is zero without check-ins`() {
        assertEquals(0, calculateStreak(emptyList(), today))
    }

    @Test
    fun `sums every ledger movement`() {
        val ledger = listOf(
            LedgerEntry("1", LedgerType.EARN, 10, "打卡", "2026-11-30", 1L, "a"),
            LedgerEntry("2", LedgerType.REDEEM, -4, "兑换", "2026-11-30", 2L, "b"),
            LedgerEntry("3", LedgerType.REFUND, 4, "退回", "2026-11-30", 3L, "b"),
        )

        assertEquals(10, ledgerBalance(ledger))
    }
}