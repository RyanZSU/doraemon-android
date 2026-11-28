package com.doraemon.toolbox.ui.attendance

import org.junit.Assert.assertEquals
import org.junit.Test

class AttendanceFormatTest {

    @Test
    fun `percent keeps one decimal and handles a missing ratio`() {
        assertEquals("62.5%", formatPercent(0.625))
        assertEquals("100.0%", formatPercent(1.0))
        assertEquals("—", formatPercent(null))
    }

    @Test
    fun `days drop the decimal for whole numbers`() {
        assertEquals("21", formatDays(21.0))
        assertEquals("21.5", formatDays(21.5))
        assertEquals("0", formatDays(0.0))
    }
}