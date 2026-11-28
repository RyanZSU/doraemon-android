package com.doraemon.toolbox.data.attendance

import com.doraemon.toolbox.data.model.AttendanceDay
import com.doraemon.toolbox.data.model.AttendanceMonth
import com.doraemon.toolbox.data.model.AttendanceStatus
import com.doraemon.toolbox.data.model.AttendanceSummary
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FileAttendanceCacheTest {

    private fun monthView(month: String): AttendanceMonth = AttendanceMonth(
        month = month,
        days = listOf(
            AttendanceDay(
                date = "$month-02",
                status = AttendanceStatus.OFFICE,
                isDefault = false,
            ),
        ),
        summary = AttendanceSummary(
            totalDays = 30,
            workDays = 21.0,
            officeDays = 1,
            officeEquivalentDays = 1.0,
            homeDays = 20,
            holidayDays = 9,
            leaveFullDays = 0,
            leaveHalfDays = 0,
        ),
    )

    @Test
    fun `round trips months per user key`() = runTest {
        val file = File.createTempFile("attendance-cache", ".json").apply { delete() }
        try {
            val cache = FileAttendanceCache(file)
            val month = monthView("2026-11")

            cache.write("user-1|2026-11", month)

            assertEquals(month, cache.read("user-1|2026-11"))
            assertNull(cache.read("user-2|2026-11"))
        } finally {
            file.delete()
        }
    }

    @Test
    fun `corrupt cache is treated as empty`() = runTest {
        val file = File.createTempFile("attendance-cache", ".json")
        file.writeText("{not valid json")
        try {
            assertNull(FileAttendanceCache(file).read("user-1|2026-11"))
        } finally {
            file.delete()
        }
    }
}