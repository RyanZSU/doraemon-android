package com.doraemon.toolbox.data.diary

import com.doraemon.toolbox.data.api.ApiException
import com.doraemon.toolbox.data.model.DiaryEntry
import com.doraemon.toolbox.data.model.DiaryEntryInput
import com.doraemon.toolbox.data.model.DiaryOverview
import com.doraemon.toolbox.data.model.EncryptedBlob
import com.doraemon.toolbox.data.model.RemoteDiaryEntry
import java.io.File
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DiaryRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json { encodeDefaults = true }

    @After
    fun tearDown() {
        tempFolder.root.deleteRecursively()
    }

    private fun entry(id: String, date: Long, content: String) = DiaryEntry(
        id = id,
        diaryDate = date,
        content = content,
        createdAt = date,
        updatedAt = date,
    )

    private suspend fun newRepository(
        key: ByteArray,
        keyCheck: EncryptedBlob,
        remote: FakeRemote,
    ): DiaryRepository {
        val store = FileDiaryStore(tempFolder.newFolder(), "user-1", key)
        val repository = DiaryRepository(store, remote, key, keyCheck)
        repository.open()
        return repository
    }

    @Test
    fun `restores an empty local store from the encrypted server backup`() = runTest {
        val key = DiaryCrypto.generateKey()
        val keyCheck = DiaryCrypto.createKeyCheck(key)
        val remote = FakeRemote()
        remote.keyCheck = keyCheck
        remote.entries["server-1"] = encrypt(key, entry("server-1", 100, "服务器上的日记"))

        val repository = newRepository(key, keyCheck, remote)
        repository.sync()

        assertEquals("服务器上的日记", repository.entries.value.single().content)
        assertTrue(repository.syncState.value is DiarySyncState.Synced)
    }

    @Test
    fun `local data wins and removes server-only entries`() = runTest {
        val key = DiaryCrypto.generateKey()
        val keyCheck = DiaryCrypto.createKeyCheck(key)
        val remote = FakeRemote()
        remote.keyCheck = keyCheck
        remote.entries["server-only"] = encrypt(key, entry("server-only", 50, "旧设备"))
        remote.entries["local-1"] = encrypt(key, entry("local-1", 60, "旧内容"))

        val repository = newRepository(key, keyCheck, remote)
        repository.save(entry("local-1", 100, "新内容"))
        repository.sync()

        assertTrue("server-only" in remote.deleted)
        assertTrue("server-only" !in remote.entries)
        assertTrue("local-1" in remote.entries)
        assertEquals("新内容", repository.entries.value.single().content)
    }

    @Test
    fun `save and delete update both local and remote`() = runTest {
        val key = DiaryCrypto.generateKey()
        val keyCheck = DiaryCrypto.createKeyCheck(key)
        val remote = FakeRemote()
        val repository = newRepository(key, keyCheck, remote)

        repository.save(entry("id-1", 100, "内容"))
        assertEquals(1, repository.entries.value.size)
        // Until a sync verifies the key, saves stay local-only.
        assertTrue("id-1" !in remote.entries)

        repository.sync()
        assertTrue("id-1" in remote.entries)

        repository.delete("id-1")
        assertTrue("id-1" !in remote.entries)
        assertTrue("id-1" in remote.deleted)
        assertTrue(repository.entries.value.isEmpty())
    }

    @Test
    fun `wrong key is reported instead of overwriting the server`() = runTest {
        val key = DiaryCrypto.generateKey()
        val other = DiaryCrypto.generateKey()
        val remote = FakeRemote()
        remote.keyCheck = DiaryCrypto.createKeyCheck(other)
        remote.entries["server-1"] = encrypt(other, entry("server-1", 100, "别动我"))

        val repository = newRepository(key, DiaryCrypto.createKeyCheck(key), remote)
        repository.save(entry("local-1", 100, "本地"))
        repository.sync()

        assertTrue(repository.syncState.value is DiarySyncState.Failed)
        assertTrue("server-1" in remote.entries)
        assertTrue("local-1" !in remote.entries)
    }

    @Test
    fun `imports the old backup and encrypts it to the server`() = runTest {
        val key = DiaryCrypto.generateKey()
        val keyCheck = DiaryCrypto.createKeyCheck(key)
        val remote = FakeRemote()
        val repository = newRepository(key, keyCheck, remote)
        val backup = """
            {"version":1,"entries":[
              {"diaryDate":100,"content":"旧日记一","createdAt":90,"updatedAt":100,"tags":["家庭"]},
              {"diaryDate":200,"content":"旧日记二","createdAt":190,"updatedAt":200,"tags":[]}
            ]}
        """.trimIndent()

        val result = repository.importOldBackup(backup)

        assertEquals(2, result.imported)
        assertEquals(0, result.skipped)
        assertEquals(2, repository.entries.value.size)
        assertEquals(2, remote.entries.size)
        assertEquals(keyCheck.iv, remote.keyCheck?.iv)
    }

    private fun encrypt(key: ByteArray, entry: DiaryEntry): EncryptedBlob =
        DiaryCrypto.encryptToBlob(key, json.encodeToString(entry).toByteArray())

    private class FakeRemote : DiaryRemoteGateway {
        var keyCheck: EncryptedBlob? = null
        val entries = linkedMapOf<String, EncryptedBlob>()
        val deleted = mutableListOf<String>()
        var failure: ApiException? = null

        override suspend fun overview(): DiaryOverview {
            failure?.let { throw it }
            return DiaryOverview(
                keyCheck = keyCheck,
                entries = entries.map { (id, blob) ->
                    RemoteDiaryEntry(clientId = id, iv = blob.iv, payload = blob.payload)
                },
            )
        }

        override suspend fun putVault(keyCheck: EncryptedBlob) {
            failure?.let { throw it }
            if (this.keyCheck != null) {
                throw ApiException(409, "already exists")
            }
            this.keyCheck = keyCheck
        }

        override suspend fun putEntry(clientId: String, blob: EncryptedBlob) {
            failure?.let { throw it }
            entries[clientId] = blob
        }

        override suspend fun putEntries(entries: List<DiaryEntryInput>) {
            failure?.let { throw it }
            for (entry in entries) {
                this.entries[entry.clientId] = EncryptedBlob(entry.iv, entry.payload)
            }
        }

        override suspend fun deleteEntry(clientId: String) {
            failure?.let { throw it }
            deleted += clientId
            entries.remove(clientId)
        }
    }
}