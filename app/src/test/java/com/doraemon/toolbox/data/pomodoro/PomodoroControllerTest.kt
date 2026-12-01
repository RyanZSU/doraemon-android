package com.doraemon.toolbox.data.pomodoro

import com.doraemon.toolbox.testutil.MainDispatcherRule
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PomodoroControllerTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val minute = 60_000L
    private val startTime = Instant.parse("2026-12-01T08:00:00Z").toEpochMilli()
    private var currentTime = startTime
    private var sessionCounter = 0

    private data class CompletedCall(
        val completed: String,
        val next: String,
        val autoStarted: Boolean,
    )

    private class FakeGateway(
        var dashboardData: PomodoroDashboard,
        var currentUser: String? = "user-1",
    ) : PomodoroGateway {
        override val syncStatus =
            MutableStateFlow<PomodoroSyncStatus>(PomodoroSyncStatus.Idle)
        val sessions = mutableListOf<FocusSession>()
        var saveActiveCalls = 0
        var recordCalls = 0
        var lastRecorded: FocusSession? = null
        var backupCalls = 0

        override suspend fun currentUserId(): String? = currentUser

        override suspend fun dashboard(): PomodoroDashboard = dashboardData

        override suspend fun localDashboard(): PomodoroDashboard = dashboardData

        override suspend fun saveActive(active: ActiveTimer): PomodoroDashboard {
            saveActiveCalls += 1
            dashboardData = dashboardData.copy(active = active)
            return dashboardData
        }

        override suspend fun saveSettings(settings: PomodoroSettings): PomodoroDashboard {
            dashboardData = dashboardData.copy(settings = settings)
            return dashboardData
        }

        override suspend fun recordFocusSession(
            session: FocusSession,
            nextActive: ActiveTimer,
        ): PomodoroDashboard {
            recordCalls += 1
            lastRecorded = session
            sessions += session
            dashboardData = dashboardData.copy(
                sessions = sessions.sortedByDescending { it.completedAt },
                active = nextActive,
            )
            return dashboardData
        }

        override suspend fun backupNow(): PomodoroSyncStatus {
            backupCalls += 1
            return PomodoroSyncStatus.Synced(0L)
        }
    }

    private class FakeScheduler : PomodoroScheduler {
        val scheduled = mutableListOf<Triple<String, String, Long>>()
        var cancelCount = 0
        var exact = true

        override fun schedule(ownerUserId: String, sessionId: String, endAtMillis: Long) {
            scheduled += Triple(ownerUserId, sessionId, endAtMillis)
        }

        override fun cancel() {
            cancelCount += 1
        }

        override fun canScheduleExact(): Boolean = exact
    }

    private class FakeNotifier : PomodoroNotifier {
        val running = mutableListOf<Triple<String, Long, String>>()
        val completed = mutableListOf<CompletedCall>()
        var hideCount = 0

        override fun showRunning(phase: String, endAtMillis: Long, label: String) {
            running += Triple(phase, endAtMillis, label)
        }

        override fun hideRunning() {
            hideCount += 1
        }

        override fun notifyCompleted(
            completedPhase: String,
            nextPhase: String,
            autoStarted: Boolean,
            settings: PomodoroSettings,
        ) {
            completed += CompletedCall(completedPhase, nextPhase, autoStarted)
        }

        override fun hasNotificationPermission(): Boolean = true
    }

    private fun dashboard(
        settings: PomodoroSettings = PomodoroSettings(),
        active: ActiveTimer = PomodoroEngine.idle(
            PomodoroPhase.FOCUS,
            settings.focusMinutes,
            0,
        ),
        sessions: List<FocusSession> = emptyList(),
    ): PomodoroDashboard = PomodoroDashboard(
        settings = settings,
        sessions = sessions,
        active = active,
        today = PomodoroTodayStats(),
    )

    private fun TestScope.controller(
        gateway: FakeGateway,
        scheduler: FakeScheduler,
        notifier: FakeNotifier,
    ): PomodoroController = PomodoroController(
        gateway = gateway,
        scheduler = scheduler,
        notifier = notifier,
        now = { currentTime },
        sessionIdFactory = { "s${++sessionCounter}" },
        scope = this,
        collectorScope = backgroundScope,
    )

    @Test
    fun `loads and starts a focus phase`() = runTest {
        val gateway = FakeGateway(dashboard())
        val scheduler = FakeScheduler()
        val notifier = FakeNotifier()
        val controller = controller(gateway, scheduler, notifier)

        controller.ensureLoaded("user-1")
        advanceUntilIdle()
        assertFalse(controller.state.value.loading)
        assertEquals(PomodoroStatus.IDLE, controller.state.value.dashboard?.active?.status)

        controller.start()
        advanceUntilIdle()

        val active = controller.state.value.dashboard?.active
        assertEquals(PomodoroStatus.RUNNING, active?.status)
        assertEquals("s1", active?.sessionId)
        assertEquals(startTime + 25 * minute, active?.endAt)
        assertEquals("s1", scheduler.scheduled.last().second)
        assertEquals(PomodoroPhase.FOCUS, notifier.running.last().first)
    }

    @Test
    fun `pause and resume keep the remaining time`() = runTest {
        val gateway = FakeGateway(dashboard())
        val scheduler = FakeScheduler()
        val notifier = FakeNotifier()
        val controller = controller(gateway, scheduler, notifier)
        controller.ensureLoaded("user-1")
        advanceUntilIdle()
        controller.start()
        advanceUntilIdle()

        currentTime = startTime + 5 * minute
        controller.pause()
        advanceUntilIdle()
        var active = controller.state.value.dashboard?.active
        assertEquals(PomodoroStatus.PAUSED, active?.status)
        assertEquals(20 * minute, active?.remainingMillis)
        assertTrue(scheduler.cancelCount >= 2)
        assertTrue(notifier.hideCount >= 2)

        controller.start()
        advanceUntilIdle()
        active = controller.state.value.dashboard?.active
        assertEquals(PomodoroStatus.RUNNING, active?.status)
        assertEquals("s2", active?.sessionId)
        assertEquals(currentTime + 20 * minute, active?.endAt)
    }

    @Test
    fun `focus completion records once and auto-starts a short break`() = runTest {
        val gateway = FakeGateway(dashboard())
        val scheduler = FakeScheduler()
        val notifier = FakeNotifier()
        val controller = controller(gateway, scheduler, notifier)
        controller.ensureLoaded("user-1")
        advanceUntilIdle()
        controller.start()
        advanceUntilIdle()

        val sessionId = controller.state.value.dashboard?.active?.sessionId ?: ""
        val endAt = controller.state.value.dashboard?.active?.endAt ?: 0L
        currentTime = endAt
        controller.handleAlarm("user-1", sessionId) {}
        advanceUntilIdle()

        val active = controller.state.value.dashboard?.active
        assertEquals(1, gateway.recordCalls)
        assertEquals(sessionId, gateway.lastRecorded?.id)
        assertEquals(PomodoroPhase.SHORT_BREAK, active?.phase)
        assertEquals(PomodoroStatus.RUNNING, active?.status)
        assertEquals(1, active?.completedInCycle)
        assertEquals(
            CompletedCall(PomodoroPhase.FOCUS, PomodoroPhase.SHORT_BREAK, true),
            notifier.completed.single(),
        )
        assertEquals(active?.sessionId, scheduler.scheduled.last().second)

        controller.handleAlarm("user-1", sessionId) {}
        advanceUntilIdle()
        assertEquals(1, gateway.recordCalls)
    }

    @Test
    fun `the fourth focus enters a long break`() = runTest {
        val settings = PomodoroSettings()
        val active = PomodoroEngine.idle(PomodoroPhase.FOCUS, 25, 3)
        val gateway = FakeGateway(dashboard(settings = settings, active = active))
        val scheduler = FakeScheduler()
        val notifier = FakeNotifier()
        val controller = controller(gateway, scheduler, notifier)
        controller.ensureLoaded("user-1")
        advanceUntilIdle()
        controller.start()
        advanceUntilIdle()

        currentTime = controller.state.value.dashboard?.active?.endAt ?: 0L
        val sessionId = controller.state.value.dashboard?.active?.sessionId ?: ""
        controller.handleAlarm("user-1", sessionId) {}
        advanceUntilIdle()

        val updated = controller.state.value.dashboard?.active
        assertEquals(PomodoroPhase.LONG_BREAK, updated?.phase)
        assertEquals(4, updated?.completedInCycle)
        assertEquals(
            CompletedCall(PomodoroPhase.FOCUS, PomodoroPhase.LONG_BREAK, true),
            notifier.completed.single(),
        )
    }

    @Test
    fun `auto-start can be disabled for breaks`() = runTest {
        val settings = PomodoroSettings(autoStartBreaks = false)
        val gateway = FakeGateway(dashboard(settings = settings))
        val scheduler = FakeScheduler()
        val notifier = FakeNotifier()
        val controller = controller(gateway, scheduler, notifier)
        controller.ensureLoaded("user-1")
        advanceUntilIdle()
        controller.start()
        advanceUntilIdle()

        currentTime = controller.state.value.dashboard?.active?.endAt ?: 0L
        val sessionId = controller.state.value.dashboard?.active?.sessionId ?: ""
        controller.handleAlarm("user-1", sessionId) {}
        advanceUntilIdle()

        val updated = controller.state.value.dashboard?.active
        assertEquals(PomodoroPhase.SHORT_BREAK, updated?.phase)
        assertEquals(PomodoroStatus.IDLE, updated?.status)
        assertEquals(
            CompletedCall(PomodoroPhase.FOCUS, PomodoroPhase.SHORT_BREAK, false),
            notifier.completed.single(),
        )
    }

    @Test
    fun `break completion returns to an idle focus`() = runTest {
        val settings = PomodoroSettings()
        val breakActive = ActiveTimer(
            phase = PomodoroPhase.SHORT_BREAK,
            status = PomodoroStatus.RUNNING,
            sessionId = "break-1",
            startedAt = startTime,
            endAt = startTime + 5 * minute,
            durationMinutes = 5,
            remainingMillis = 5 * minute,
            completedInCycle = 1,
        )
        val gateway = FakeGateway(
            dashboard(settings = settings, active = breakActive),
            currentUser = "user-1",
        )
        val scheduler = FakeScheduler()
        val notifier = FakeNotifier()
        val controller = controller(gateway, scheduler, notifier)

        currentTime = breakActive.endAt
        controller.handleAlarm("user-1", "break-1") {}
        advanceUntilIdle()

        val updated = controller.state.value.dashboard?.active
        assertEquals(PomodoroPhase.FOCUS, updated?.phase)
        assertEquals(PomodoroStatus.IDLE, updated?.status)
        assertEquals(0, gateway.recordCalls)
        assertEquals(
            CompletedCall(PomodoroPhase.SHORT_BREAK, PomodoroPhase.FOCUS, false),
            notifier.completed.single(),
        )
    }

    @Test
    fun `a stale overdue focus is discarded without a record`() = runTest {
        val stale = ActiveTimer(
            phase = PomodoroPhase.FOCUS,
            status = PomodoroStatus.RUNNING,
            sessionId = "stale",
            startedAt = startTime - 4 * 60 * minute,
            endAt = startTime - 3 * 60 * minute,
            durationMinutes = 25,
            remainingMillis = 0L,
        )
        val gateway = FakeGateway(dashboard(active = stale))
        val scheduler = FakeScheduler()
        val notifier = FakeNotifier()
        val controller = controller(gateway, scheduler, notifier)

        controller.ensureLoaded("user-1")
        advanceUntilIdle()

        val updated = controller.state.value.dashboard?.active
        assertEquals(0, gateway.recordCalls)
        assertEquals(PomodoroPhase.FOCUS, updated?.phase)
        assertEquals(PomodoroStatus.IDLE, updated?.status)
        assertTrue(controller.state.value.notice?.contains("超时") == true)
    }

    @Test
    fun `an alarm for another account is ignored`() = runTest {
        val gateway = FakeGateway(dashboard())
        val scheduler = FakeScheduler()
        val notifier = FakeNotifier()
        val controller = controller(gateway, scheduler, notifier)
        controller.ensureLoaded("user-1")
        advanceUntilIdle()
        controller.start()
        advanceUntilIdle()

        val active = controller.state.value.dashboard?.active
        currentTime = active?.endAt ?: 0L
        controller.handleAlarm("user-2", active?.sessionId ?: "") {}
        advanceUntilIdle()

        assertEquals(0, gateway.recordCalls)
        assertTrue(controller.state.value.dashboard?.active?.status == PomodoroStatus.RUNNING)
    }

    @Test
    fun `signing out pauses the running timer`() = runTest {
        val gateway = FakeGateway(dashboard())
        val scheduler = FakeScheduler()
        val notifier = FakeNotifier()
        val controller = controller(gateway, scheduler, notifier)
        controller.ensureLoaded("user-1")
        advanceUntilIdle()
        controller.start()
        advanceUntilIdle()

        currentTime = startTime + 5 * minute
        controller.pauseForSignOut()

        val active = gateway.dashboardData.active
        assertEquals(PomodoroStatus.PAUSED, active.status)
        assertEquals(20 * minute, active.remainingMillis)
        assertTrue(controller.state.value.loading)
    }
}