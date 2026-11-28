package com.doraemon.toolbox.ui.attendance

import com.doraemon.toolbox.data.api.ApiException
import com.doraemon.toolbox.data.attendance.AttendanceGateway
import com.doraemon.toolbox.data.model.AttendanceDay
import com.doraemon.toolbox.data.model.AttendanceMonth
import com.doraemon.toolbox.data.model.AttendanceStatus
import com.doraemon.toolbox.data.model.AttendanceSummary
import com.doraemon.toolbox.testutil.MainDispatcherRule
import java.time.YearMonth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AttendanceViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val november = YearMonth.of(2026, 11)

    private fun monthView(month: String, officeDays: Int = 0): AttendanceMonth =
        AttendanceMonth(
            month = month,
            days = listOf(
                AttendanceDay(
                    date = "$month-02",
                    status = if (officeDays > 0) {
                        AttendanceStatus.OFFICE
                    } else {
                        AttendanceStatus.HOME
                    },
                    isDefault = officeDays == 0,
                ),
            ),
            summary = AttendanceSummary(
                totalDays = 30,
                workDays = 21.0,
                officeDays = officeDays,
                officeEquivalentDays = officeDays.toDouble(),
                homeDays = 21 - officeDays,
                holidayDays = 9,
                leaveFullDays = 0,
                leaveHalfDays = 0,
            ),
        )

    private class FakeGateway : AttendanceGateway {
        val requestedMonths = mutableListOf<String>()
        var failure: ApiException? = null
        var setResult: AttendanceMonth? = null
        var cachedResult: AttendanceMonth? = null

        override suspend fun cachedMonth(month: String): AttendanceMonth? = cachedResult

        override suspend fun month(month: String): AttendanceMonth {
            requestedMonths += month
            failure?.let { throw it }
            return defaultView(month)
        }

        override suspend fun setDay(date: String, status: String): AttendanceMonth {
            failure?.let { throw it }
            return setResult ?: defaultView(date.substring(0, 7))
        }

        override suspend fun resetDay(date: String): AttendanceMonth {
            failure?.let { throw it }
            return setResult ?: defaultView(date.substring(0, 7))
        }

        private fun defaultView(month: String): AttendanceMonth = AttendanceMonth(
            month = month,
            days = emptyList(),
            summary = AttendanceSummary(
                totalDays = 30,
                workDays = 21.0,
                officeDays = 0,
                officeEquivalentDays = 0.0,
                homeDays = 21,
                holidayDays = 9,
                leaveFullDays = 0,
                leaveHalfDays = 0,
            ),
        )
    }

    @Test
    fun `loads the initial month`() = runTest {
        val gateway = FakeGateway()

        val viewModel = AttendanceViewModel(gateway, initialMonth = november)
        advanceUntilIdle()

        assertEquals(listOf("2026-11"), gateway.requestedMonths)
        assertEquals("2026-11", viewModel.state.value.data?.month)
        assertFalse(viewModel.state.value.loading)
    }

    @Test
    fun `switches to the previous month`() = runTest {
        val gateway = FakeGateway()
        val viewModel = AttendanceViewModel(gateway, initialMonth = november)
        advanceUntilIdle()

        viewModel.previousMonth()
        advanceUntilIdle()

        assertEquals(YearMonth.of(2026, 10), viewModel.state.value.month)
        assertEquals("2026-10", viewModel.state.value.data?.month)
    }

    @Test
    fun `stores the updated month after a status change`() = runTest {
        val gateway = FakeGateway()
        val viewModel = AttendanceViewModel(gateway, initialMonth = november)
        advanceUntilIdle()

        gateway.setResult = monthView("2026-11", officeDays = 1)
        viewModel.setStatus("2026-11-02", AttendanceStatus.OFFICE)
        advanceUntilIdle()

        assertEquals(1, viewModel.state.value.data?.summary?.officeDays)
        assertFalse(viewModel.state.value.saving)
    }

    @Test
    fun `auth failure invalidates the session`() = runTest {
        val gateway = FakeGateway()
        gateway.failure = ApiException(401, "登录已过期")
        var expired = false

        AttendanceViewModel(
            gateway = gateway,
            onSessionExpired = { expired = true },
            initialMonth = november,
        )
        advanceUntilIdle()

        assertTrue(expired)
    }

    @Test
    fun `falls back to cached data when the network fails`() = runTest {
        val gateway = FakeGateway()
        gateway.cachedResult = monthView("2026-11", officeDays = 3)
        gateway.failure = ApiException(-1, "无法连接服务器")

        val viewModel = AttendanceViewModel(gateway, initialMonth = november)
        advanceUntilIdle()

        assertEquals(3, viewModel.state.value.data?.summary?.officeDays)
        assertEquals("无法连接服务器（当前显示本地缓存）", viewModel.state.value.error)
        assertFalse(viewModel.state.value.loading)
        assertFalse(viewModel.state.value.refreshing)
    }

    @Test
    fun `save failure keeps the calendar and shows the message`() = runTest {
        val gateway = FakeGateway()
        val viewModel = AttendanceViewModel(gateway, initialMonth = november)
        advanceUntilIdle()

        gateway.failure = ApiException(500, "服务端暂时不可用")
        viewModel.setStatus("2026-11-02", AttendanceStatus.OFFICE)
        advanceUntilIdle()

        assertEquals("服务端暂时不可用", viewModel.state.value.error)
        assertNotNull(viewModel.state.value.data)
        assertFalse(viewModel.state.value.saving)
    }
}