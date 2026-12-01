package com.doraemon.toolbox.data.pomodoro

import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PomodoroRepositoryTest {

    private val clock: Clock = Clock.fixed(
        Instant.parse("2026-12-01T08:00:00Z"),
        ZoneOffset.UTC,
    )
    private val now = clock.millis()
    private val minute = 60_000L

    private class MemoryStore : PomodoroStore {
        val users = mutableMapOf<String, StoredPomodoro>()

        override suspend fun read(userId: String): StoredPomodoro? = users[userId]

        override suspend fun write(userId: String, stored: StoredPomodoro) {
            users[userId] = stored
        }
    }

    private class FakeRemote : PomodoroRemoteGateway {
        var snapshot: PomodoroRemoteSnapshot? = null
        var fetchError: Exception? = null
        var uploadError: Exception? = null
        val uploads = mutableListOf<PomodoroBackupPayload>()
        val owners = mutableListOf<String>()

        override suspend fun fetch(ownerUserId: String): PomodoroRemoteSnapshot? {
            fetchError?.let { throw it }
            return snapshot
        }

        override suspend fun upload(
            ownerUserId: String,
            payload: PomodoroBackupPayload,
        ): PomodoroRemoteSnapshot {
            uploadError?.let { throw it }
            uploads += payload
            owners += ownerUserId
            return PomodoroRemoteSnapshot(
                exists = true,
                data = payload,
                updatedAt = "2026-12-01T08:00:00.000Z",
            )
        }
    }

    private fun TestScope.repository(
        store: PomodoroStore,
        remote: PomodoroRemoteGateway,
        userId: String = "user-1",
    ): PomodoroRepository = PomodoroRepository(
        store = store,
        remote = remote,
        userIdProvider = { userId },
        clock = clock,
        syncScope = this,
    )

    private fun session(
        id: String,
        completedAt: Long,
        minutes: Int = 25,
        label: String = "",
    ): FocusSession = FocusSession(
        id = id,
        startedAt = completedAt - minutes * minute,
        completedAt = completedAt,
        durationMinutes = minutes,
        label = label,
    )

    @Test
    fun `fresh local and cloud backup restores settings and sessions`() = runTest {
        val store = MemoryStore()
        val remote = FakeRemote().apply {
            snapshot = PomodoroRemoteSnapshot(
                exists = true,
                data = PomodoroBackupPayload(
                    settings = PomodoroSettings(focusMinutes = 30),
                    sessions = listOf(session("remote", now - 1_000L)),
                    settingsUpdatedAt = 5L,
                ),
                updatedAt = "2026-12-01T07:00:00.000Z",
            )
        }
        val repo = repository(store, remote)

        val dashboard = repo.dashboard()
        advanceUntilIdle()

        assertEquals(30, dashboard.settings.focusMinutes)
        assertEquals(listOf("remote"), dashboard.sessions.map { it.id })
        assertEquals(PomodoroPhase.FOCUS, dashboard.active.phase)
        assertEquals(PomodoroStatus.IDLE, dashboard.active.status)
        assertEquals(30, dashboard.active.durationMinutes)
        assertFalse(store.users.getValue("user-1").pendingRemoteRestore)
        assertTrue(remote.uploads.isEmpty())
        assertTrue(repo.syncStatus.value is PomodoroSyncStatus.Synced)
    }

    @Test
    fun `fresh local with no cloud backup seeds defaults and uploads`() = runTest {
        val store = MemoryStore()
        val remote = FakeRemote()
        val repo = repository(store, remote)

        val dashboard = repo.dashboard()
        advanceUntilIdle()

        assertEquals(25, dashboard.settings.focusMinutes)
        assertEquals(PomodoroStatus.IDLE, dashboard.active.status)
        assertFalse(store.users.getValue("user-1").pendingRemoteRestore)
        assertEquals(1, remote.uploads.size)
        assertEquals("user-1", remote.owners.single())
        assertTrue(repo.syncStatus.value is PomodoroSyncStatus.Synced)
    }

    @Test
    fun `fetch failure marks the seed pending and does not upload`() = runTest {
        val store = MemoryStore()
        val remote = FakeRemote().apply {
            fetchError = RuntimeException("无法连接服务器")
        }
        val repo = repository(store, remote)

        val dashboard = repo.dashboard()
        advanceUntilIdle()

        assertEquals(25, dashboard.settings.focusMinutes)
        assertTrue(store.users.getValue("user-1").pendingRemoteRestore)
        assertTrue(remote.uploads.isEmpty())
        assertTrue(repo.syncStatus.value is PomodoroSyncStatus.Failed)
    }

    @Test
    fun `pending local data merges with the cloud instead of overwriting it`() = runTest {
        val active = ActiveTimer(
            phase = PomodoroPhase.FOCUS,
            status = PomodoroStatus.RUNNING,
            sessionId = "active",
            startedAt = now - minute,
            endAt = now + 5 * minute,
            durationMinutes = 30,
            remainingMillis = 5 * minute,
        )
        val store = MemoryStore().apply {
            users["user-1"] = StoredPomodoro(
                data = PomodoroData(
                    settings = PomodoroSettings(focusMinutes = 30),
                    sessions = listOf(session("local", now - 1_000L)),
                    active = active,
                    settingsUpdatedAt = now,
                ),
                pendingRemoteRestore = true,
            )
        }
        val remote = FakeRemote().apply {
            snapshot = PomodoroRemoteSnapshot(
                exists = true,
                data = PomodoroBackupPayload(
                    settings = PomodoroSettings(focusMinutes = 25),
                    sessions = listOf(session("remote", now - 2_000L)),
                    settingsUpdatedAt = 0L,
                ),
            )
        }
        val repo = repository(store, remote)

        val dashboard = repo.dashboard()
        advanceUntilIdle()

        assertEquals(30, dashboard.settings.focusMinutes)
        assertEquals(
            listOf("local", "remote"),
            dashboard.sessions.map { it.id },
        )
        assertEquals("active", dashboard.active.sessionId)
        assertEquals(PomodoroStatus.RUNNING, dashboard.active.status)
        assertFalse(store.users.getValue("user-1").pendingRemoteRestore)
        assertEquals(1, remote.uploads.size)
        assertEquals(30, remote.uploads.single().settings.focusMinutes)
        assertEquals(2, remote.uploads.single().sessions.size)
    }

    @Test
    fun `saving settings validates updates the idle phase and uploads`() = runTest {
        val store = MemoryStore()
        val remote = FakeRemote()
        val repo = repository(store, remote)
        repo.dashboard()
        advanceUntilIdle()
        remote.uploads.clear()

        val settings = PomodoroSettings(
            focusMinutes = 30,
            shortBreakMinutes = 7,
            longBreakMinutes = 20,
            longBreakInterval = 3,
        )
        val updated = repo.saveSettings(settings)
        advanceUntilIdle()

        assertEquals(30, updated.settings.focusMinutes)
        assertEquals(30, updated.active.durationMinutes)
        assertEquals(30 * minute, updated.active.remainingMillis)
        assertEquals(1, remote.uploads.size)
        assertEquals(30, remote.uploads.single().settings.focusMinutes)

        val invalid = runCatching {
            repo.saveSettings(settings.copy(focusMinutes = 0))
        }.exceptionOrNull()
        assertTrue(invalid is PomodoroException)
        assertEquals("专注时长请填 1-180 分钟", invalid?.message)
    }

    @Test
    fun `recording a focus session appends deduplicates and uploads`() = runTest {
        val store = MemoryStore()
        val remote = FakeRemote()
        val repo = repository(store, remote)
        repo.dashboard()
        advanceUntilIdle()
        remote.uploads.clear()

        val session = session("s-1", now, minutes = 25, label = "写周报")
        val next = PomodoroEngine.idle(PomodoroPhase.LONG_BREAK, 15, 4)
        val updated = repo.recordFocusSession(session, next)
        advanceUntilIdle()

        assertEquals("s-1", updated.sessions.first().id)
        assertEquals(PomodoroPhase.LONG_BREAK, updated.active.phase)
        assertEquals(4, updated.active.completedInCycle)
        assertEquals(1, remote.uploads.size)
        assertEquals(1, remote.uploads.single().sessions.size)

        repo.recordFocusSession(session, next)
        advanceUntilIdle()
        assertEquals(1, store.users.getValue("user-1").data.sessions.size)
    }

    @Test
    fun `saving the active timer never uploads`() = runTest {
        val store = MemoryStore()
        val remote = FakeRemote()
        val repo = repository(store, remote)
        repo.dashboard()
        advanceUntilIdle()
        remote.uploads.clear()

        val running = PomodoroEngine.running(
            PomodoroPhase.FOCUS,
            25,
            0,
            now,
            "s-1",
        )
        val updated = repo.saveActive(running)
        advanceUntilIdle()

        assertEquals("s-1", updated.active.sessionId)
        assertEquals(PomodoroStatus.RUNNING, updated.active.status)
        assertTrue(remote.uploads.isEmpty())
    }

    @Test
    fun `backup now uploads the latest local snapshot`() = runTest {
        val store = MemoryStore()
        val remote = FakeRemote()
        val repo = repository(store, remote)
        repo.dashboard()
        advanceUntilIdle()
        remote.uploads.clear()

        val status = repo.backupNow()

        assertTrue(status is PomodoroSyncStatus.Synced)
        assertEquals(1, remote.uploads.size)
        assertEquals("user-1", repo.currentUserId())
    }
}