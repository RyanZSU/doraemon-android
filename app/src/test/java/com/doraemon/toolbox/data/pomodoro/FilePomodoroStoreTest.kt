package com.doraemon.toolbox.data.pomodoro

import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FilePomodoroStoreTest {

    private fun sample(label: String): StoredPomodoro = StoredPomodoro(
        data = PomodoroData(
            settings = PomodoroSettings(focusMinutes = 30),
            sessions = listOf(
                FocusSession(
                    id = "session-1",
                    startedAt = 1L,
                    completedAt = 2L,
                    durationMinutes = 30,
                    label = label,
                ),
            ),
            active = ActiveTimer(
                phase = PomodoroPhase.SHORT_BREAK,
                status = PomodoroStatus.PAUSED,
                durationMinutes = 5,
                remainingMillis = 60_000L,
                completedInCycle = 1,
            ),
        ),
        pendingRemoteRestore = true,
    )

    @Test
    fun `round trips per user with runtime and pending marker`() = runTest {
        val file = File.createTempFile("pomodoro-store", ".json").apply { delete() }
        try {
            val store = FilePomodoroStore(file)
            store.write("user-1", sample("写周报"))
            store.write("user-2", sample("看文档").copy(pendingRemoteRestore = false))

            val first = store.read("user-1")
            assertEquals("写周报", first?.data?.sessions?.first()?.label)
            assertEquals(30, first?.data?.settings?.focusMinutes)
            assertEquals(PomodoroPhase.SHORT_BREAK, first?.data?.active?.phase)
            assertEquals(60_000L, first?.data?.active?.remainingMillis)
            assertTrue(first?.pendingRemoteRestore == true)

            val second = store.read("user-2")
            assertEquals("看文档", second?.data?.sessions?.first()?.label)
            assertEquals(false, second?.pendingRemoteRestore)
            assertNull(store.read("user-3"))
        } finally {
            file.delete()
        }
    }

    @Test
    fun `corrupt file is treated as empty`() = runTest {
        val file = File.createTempFile("pomodoro-store", ".json")
        file.writeText("{not valid json")
        try {
            assertNull(FilePomodoroStore(file).read("user-1"))
        } finally {
            file.delete()
        }
    }
}