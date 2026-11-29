package com.doraemon.toolbox.ui.checkin

import com.doraemon.toolbox.data.checkin.CheckinRecord
import com.doraemon.toolbox.data.checkin.LedgerType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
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
}