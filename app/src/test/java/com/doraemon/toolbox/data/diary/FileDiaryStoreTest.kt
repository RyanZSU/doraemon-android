package com.doraemon.toolbox.data.diary

import com.doraemon.toolbox.data.model.DiaryDraft
import com.doraemon.toolbox.data.model.DiaryEntry
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileDiaryStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @After
    fun tearDown() {
        tempFolder.root.deleteRecursively()
    }

    private fun entry(id: String, date: Long, content: String) = DiaryEntry(
        id = id,
        diaryDate = date,
        content = content,
        tags = listOf("家庭"),
        createdAt = date,
        updatedAt = date,
    )

    @Test
    fun `entries and drafts survive reopening`() = runTest {
        val key = DiaryCrypto.generateKey()
        val base = tempFolder.newFolder("diary-root")

        val first = FileDiaryStore(base, "user-1", key)
        first.open()
        first.saveEntry(entry("id-1", 100, "第一篇"))
        first.saveDraft(
            DiaryDraft(
                key = "new",
                diaryDate = 100,
                content = "写一半",
                tagsText = "家庭",
                updatedAt = 123,
            ),
        )

        val reopened = FileDiaryStore(base, "user-1", key.copyOf())
        reopened.open()
        assertEquals(1, reopened.entries.value.size)
        assertEquals("第一篇", reopened.entries.value.first().content)
        assertEquals("写一半", reopened.draft("new")?.content)
    }

    @Test
    fun `rekeying keeps data readable with the new key only`() = runTest {
        val oldKey = DiaryCrypto.generateKey()
        val newKey = DiaryCrypto.generateKey()
        val base = tempFolder.newFolder("diary-root")

        val first = FileDiaryStore(base, "user-1", oldKey)
        first.open()
        first.saveEntry(entry("id-1", 100, "要迁移的内容"))
        first.rekey(newKey)
        first.close()

        val withNew = FileDiaryStore(base, "user-1", newKey)
        withNew.open()
        assertEquals("要迁移的内容", withNew.entries.value.single().content)

        val withOld = FileDiaryStore(base, "user-1", oldKey.copyOf())
        var failed = false
        try {
            withOld.open()
        } catch (_: DiaryStoreException) {
            failed = true
        }
        assertTrue(failed)
    }

    @Test
    fun `entries are sorted by diary date descending`() = runTest {
        val store = FileDiaryStore(
            tempFolder.newFolder("diary-root"),
            "user-1",
            DiaryCrypto.generateKey(),
        )
        store.open()
        store.saveEntry(entry("old", 100, "旧"))
        store.saveEntry(entry("new", 200, "新"))

        assertEquals(listOf("new", "old"), store.entries.value.map { it.id })
    }
}