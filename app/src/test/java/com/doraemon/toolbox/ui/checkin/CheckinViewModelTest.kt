package com.doraemon.toolbox.ui.checkin

import com.doraemon.toolbox.data.checkin.CheckinActionResult
import com.doraemon.toolbox.data.checkin.CheckinDashboard
import com.doraemon.toolbox.data.checkin.CheckinException
import com.doraemon.toolbox.data.checkin.CheckinGateway
import com.doraemon.toolbox.data.checkin.CheckinHistory
import com.doraemon.toolbox.data.checkin.CheckinKid
import com.doraemon.toolbox.data.checkin.CheckinSettings
import com.doraemon.toolbox.data.checkin.CheckinSummary
import com.doraemon.toolbox.data.checkin.CheckinSyncStatus
import com.doraemon.toolbox.data.checkin.CheckinTask
import com.doraemon.toolbox.data.checkin.KidSummary
import com.doraemon.toolbox.data.checkin.TodayTask
import com.doraemon.toolbox.testutil.MainDispatcherRule
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CheckinViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun dashboard(balance: Int = 0, done: Int = 0): CheckinDashboard {
        val kid = CheckinKid("kid-1", "宝贝", "🐻", "#FF8A3D", 1L)
        return CheckinDashboard(
            kid = kid,
            kids = listOf(
                KidSummary(
                    id = kid.id,
                    name = kid.name,
                    avatar = kid.avatar,
                    color = kid.color,
                    isActive = true,
                    balance = balance,
                    todayDone = done,
                    todayTotal = 1,
                ),
            ),
            summary = CheckinSummary(
                balance = balance,
                totalEarned = balance,
                totalSpent = 0,
                todayEarned = balance,
                todayDone = done,
                todayTotal = 1,
                progressPercent = if (done > 0) 100 else 0,
                streakDays = if (done > 0) 1 else 0,
                totalCheckins = done,
                redeemedMinutes = 0,
                todayRedeemedMinutes = 0,
            ),
            todayTasks = listOf(
                TodayTask(
                    id = "task-1",
                    title = "读书",
                    emoji = "📖",
                    points = 5,
                    done = done > 0,
                    checkinId = if (done > 0) "ci-1" else null,
                    createdAt = if (done > 0) 1L else null,
                ),
            ),
            tasks = listOf(CheckinTask("task-1", "读书", 5, "📖", true, 1L)),
            settings = CheckinSettings(),
            history = CheckinHistory(),
            today = LocalDate.of(2026, 11, 30),
        )
    }

    private class FakeGateway(
        private val initial: CheckinDashboard,
    ) : CheckinGateway {
        override val syncStatus: StateFlow<CheckinSyncStatus> =
            MutableStateFlow<CheckinSyncStatus>(CheckinSyncStatus.Idle)

        var loadFailure: Exception? = null
        var actionFailure: Exception? = null
        var actionResult: CheckinActionResult = CheckinActionResult(initial)
        var backupStatus: CheckinSyncStatus = CheckinSyncStatus.Synced(1L)
        var lastTaskId: String? = null
        var lastDate: String? = null
        var lastKid: Pair<String, String>? = null

        override suspend fun dashboard(): CheckinDashboard {
            loadFailure?.let { throw it }
            return initial
        }

        override suspend fun checkIn(
            taskId: String,
            date: String,
        ): CheckinActionResult {
            lastTaskId = taskId
            lastDate = date
            actionFailure?.let { throw it }
            return actionResult
        }

        override suspend fun backupNow(): CheckinSyncStatus {
            actionFailure?.let { throw it }
            return backupStatus
        }

        override suspend fun switchKid(kidId: String) = actionResult

        override suspend fun createKid(name: String, avatar: String): CheckinActionResult {
            lastKid = name to avatar
            return actionResult
        }

        override suspend fun updateKid(
            kidId: String,
            name: String,
            avatar: String,
        ) = actionResult

        override suspend fun deleteKid(kidId: String) = actionResult

        override suspend fun saveTask(
            taskId: String?,
            title: String,
            points: Int,
            emoji: String,
        ) = actionResult

        override suspend fun deleteTask(taskId: String) = actionResult

        override suspend fun revokeCheckIn(checkinId: String) = actionResult

        override suspend fun redeem(minutes: Int) = actionResult

        override suspend fun revokeRedemption(redemptionId: String) = actionResult

        override suspend fun updateSettings(
            pointsPerBlock: Int,
            minutesPerBlock: Int,
        ) = actionResult

        override suspend fun exportJson(): String = "{\"app\":\"kid-checkin\"}"

        override suspend fun importJson(raw: String) = actionResult
    }

    @Test
    fun `loads the dashboard on init`() = runTest {
        val gateway = FakeGateway(dashboard())
        val viewModel = CheckinViewModel(gateway)
        advanceUntilIdle()

        assertEquals("宝贝", viewModel.state.value.dashboard?.kid?.name)
        assertEquals(LocalDate.of(2026, 11, 30), viewModel.state.value.selectedDate)
        assertFalse(viewModel.state.value.loading)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `shows a load error without a dashboard`() = runTest {
        val gateway = FakeGateway(dashboard()).apply {
            loadFailure = CheckinException("本机存储写入失败")
        }
        val viewModel = CheckinViewModel(gateway)
        advanceUntilIdle()

        assertNull(viewModel.state.value.dashboard)
        assertEquals("本机存储写入失败", viewModel.state.value.error)
        assertFalse(viewModel.state.value.loading)
    }

    @Test
    fun `a successful action replaces the dashboard and emits its message`() = runTest {
        val gateway = FakeGateway(dashboard()).apply {
            actionResult = CheckinActionResult(dashboard(balance = 5, done = 1), "真棒！+5 积分")
        }
        val viewModel = CheckinViewModel(gateway)
        val events = mutableListOf<CheckinEvent>()
        val job = launch { viewModel.events.collect { events += it } }
        advanceUntilIdle()

        viewModel.checkIn("task-1")
        advanceUntilIdle()

        assertEquals("task-1", gateway.lastTaskId)
        assertEquals("2026-11-30", gateway.lastDate)
        assertEquals(5, viewModel.state.value.dashboard?.summary?.balance)
        assertEquals(listOf(CheckinEvent.Message("真棒！+5 积分")), events)
        assertFalse(viewModel.state.value.busy)
        job.cancel()
    }

    @Test
    fun `a failed action keeps the dashboard and emits the reason`() = runTest {
        val gateway = FakeGateway(dashboard()).apply {
            actionFailure = CheckinException("今天已经打过卡啦")
        }
        val viewModel = CheckinViewModel(gateway)
        val events = mutableListOf<CheckinEvent>()
        val job = launch { viewModel.events.collect { events += it } }
        advanceUntilIdle()

        viewModel.checkIn("task-1")
        advanceUntilIdle()

        assertEquals(dashboard(), viewModel.state.value.dashboard)
        assertEquals(listOf(CheckinEvent.Message("今天已经打过卡啦")), events)
        assertFalse(viewModel.state.value.busy)
        job.cancel()
    }

    @Test
    fun `can move to a past day and backfill it`() = runTest {
        val gateway = FakeGateway(dashboard())
        val viewModel = CheckinViewModel(gateway)
        advanceUntilIdle()

        viewModel.selectDate(LocalDate.of(2026, 11, 28))
        assertEquals(LocalDate.of(2026, 11, 28), viewModel.state.value.selectedDate)

        viewModel.checkIn("task-1")
        advanceUntilIdle()

        assertEquals("2026-11-28", gateway.lastDate)
        assertEquals(LocalDate.of(2026, 11, 28), viewModel.state.value.selectedDate)
    }

    @Test
    fun `cannot select a future day and can step through days`() = runTest {
        val gateway = FakeGateway(dashboard())
        val viewModel = CheckinViewModel(gateway)
        advanceUntilIdle()

        viewModel.selectDate(LocalDate.of(2026, 12, 1))
        assertEquals(LocalDate.of(2026, 11, 30), viewModel.state.value.selectedDate)

        viewModel.previousDay()
        assertEquals(LocalDate.of(2026, 11, 29), viewModel.state.value.selectedDate)

        viewModel.nextDay()
        assertEquals(LocalDate.of(2026, 11, 30), viewModel.state.value.selectedDate)

        viewModel.nextDay()
        assertEquals(LocalDate.of(2026, 11, 30), viewModel.state.value.selectedDate)

        viewModel.goToday()
        assertEquals(LocalDate.of(2026, 11, 30), viewModel.state.value.selectedDate)
    }

    @Test
    fun `backup now reports success`() = runTest {
        val gateway = FakeGateway(dashboard())
        val viewModel = CheckinViewModel(gateway)
        val events = mutableListOf<CheckinEvent>()
        val job = launch { viewModel.events.collect { events += it } }
        advanceUntilIdle()

        viewModel.backupNow()
        advanceUntilIdle()

        assertEquals(listOf(CheckinEvent.Message("已备份到云端")), events)
        assertFalse(viewModel.state.value.busy)
        job.cancel()
    }

    @Test
    fun `creates a kid through the gateway`() = runTest {
        val gateway = FakeGateway(dashboard()).apply {
            actionResult = CheckinActionResult(dashboard(), "已添加，并切换为当前小朋友")
        }
        val viewModel = CheckinViewModel(gateway)
        advanceUntilIdle()

        viewModel.createKid("妹妹", "🐰")
        advanceUntilIdle()

        assertEquals("妹妹" to "🐰", gateway.lastKid)
        assertTrue(viewModel.state.value.busy.not())
    }
}