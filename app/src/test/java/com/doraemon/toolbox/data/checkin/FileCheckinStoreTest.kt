package com.doraemon.toolbox.data.checkin

import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileCheckinStoreTest {

    private fun sample(name: String): CheckinData {
        val kid = CheckinKid(
            id = "kid-1",
            name = name,
            avatar = "🐻",
            color = "#FF8A3D",
            createdAt = 1L,
        )
        return CheckinData(
            kids = listOf(kid),
            activeId = kid.id,
            settings = CheckinSettings(pointsPerBlock = 10, minutesPerBlock = 15),
            data = mapOf(
                kid.id to KidData(
                    tasks = listOf(
                        CheckinTask(
                            id = "task-1",
                            title = "读书",
                            points = 5,
                            emoji = "📖",
                            enabled = true,
                            createdAt = 1L,
                        ),
                    ),
                ),
            ),
        )
    }

    @Test
    fun `round trips per user and keeps the pending marker`() = runTest {
        val file = File.createTempFile("checkin-store", ".json").apply { delete() }
        try {
            val store = FileCheckinStore(file)
            store.write("user-1", StoredCheckin(sample("小明"), pendingRemoteRestore = true))
            store.write("user-2", StoredCheckin(sample("小红")))

            assertEquals("小明", store.read("user-1")?.data?.kids?.first()?.name)
            assertTrue(store.read("user-1")?.pendingRemoteRestore == true)
            assertEquals("小红", store.read("user-2")?.data?.kids?.first()?.name)
            assertEquals(false, store.read("user-2")?.pendingRemoteRestore)
            assertNull(store.read("user-3"))
        } finally {
            file.delete()
        }
    }

    @Test
    fun `corrupt file is treated as empty`() = runTest {
        val file = File.createTempFile("checkin-store", ".json")
        file.writeText("{not valid json")
        try {
            assertNull(FileCheckinStore(file).read("user-1"))
        } finally {
            file.delete()
        }
    }
}