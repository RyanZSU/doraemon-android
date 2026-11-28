package com.doraemon.toolbox.ui.attendance

import com.doraemon.toolbox.data.model.AttendanceStatus
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Test

class AttendanceCalendarTest {

    @Test
    fun `november 2026 starts on sunday and fills whole weeks`() {
        val cells = buildMonthCells(YearMonth.of(2026, 11))

        assertEquals(42, cells.size)
        assertEquals(6, cells.takeWhile { it == null }.size)
        assertEquals("2026-11-01", cells[6]?.toString())
        assertEquals("2026-11-30", cells[35]?.toString())
        assertEquals(6, cells.drop(36).count { it == null })
    }

    @Test
    fun `month starting on monday has no leading blanks`() {
        val cells = buildMonthCells(YearMonth.of(2026, 6))

        assertEquals("2026-06-01", cells[0]?.toString())
        assertEquals(35, cells.size)
    }

    @Test
    fun `defaults are home on weekdays and holiday on weekends`() {
        assertEquals(
            AttendanceStatus.HOME,
            defaultStatus(LocalDate.of(2026, 11, 2)),
        )
        assertEquals(
            AttendanceStatus.HOLIDAY,
            defaultStatus(LocalDate.of(2026, 11, 7)),
        )
    }
}