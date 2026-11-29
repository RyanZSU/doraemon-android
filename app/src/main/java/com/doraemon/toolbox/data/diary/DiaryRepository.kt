package com.doraemon.toolbox.data.diary

import com.doraemon.toolbox.data.model.DiaryDraft
import com.doraemon.toolbox.data.model.DiaryEntry
import com.doraemon.toolbox.data.model.DiaryEntryInput
import com.doraemon.toolbox.data.model.DiaryOverview
import com.doraemon.toolbox.data.model.EncryptedBlob
import com.doraemon.toolbox.data.model.RemoteDiaryEntry
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

sealed interface DiarySyncState {
    data object Idle : DiarySyncState
    data object Syncing : DiarySyncState
    data class Synced(val at: Long) : DiarySyncState
    data class Failed(val message: String) : DiarySyncState
}

data class OldImportResult(
    val imported: Int,
    val skipped: Int,
)

/**
 * Local-first diary repository. Saves always write the encrypted local files
 * first; the server is a mirror/backup. On sync, local data wins when both
 * sides have entries; an empty local store is restored from the server.
 */
class DiaryRepository(
    private val store: FileDiaryStore,
    private val remote: DiaryRemoteGateway,
    private var key: ByteArray,
    initialKeyCheck: EncryptedBlob,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val mutex = Mutex()

    private var localKeyCheck: EncryptedBlob = initialKeyCheck

    /** True once sync has confirmed that the local key matches the server vault. */
    @Volatile
    private var serverVerified = false

    @Volatile
    private var closed = false

    val entries: StateFlow<List<DiaryEntry>> = store.entries

    private val _syncState = MutableStateFlow<DiarySyncState>(DiarySyncState.Idle)
    val syncState: StateFlow<DiarySyncState> = _syncState.asStateFlow()

    suspend fun open() = store.open()

    suspend fun sync() = withContext(Dispatchers.IO) {
        mutex.withLock { syncLocked() }
    }

    suspend fun save(entry: DiaryEntry) = withContext(Dispatchers.IO) {
        store.saveEntry(entry)
        // A long sync must not block the editor. Until the key is verified the
        // entry stays local and the running/later sync will upload it.
        if (closed || !serverVerified) {
            return@withContext
        }
        try {
            remote.putEntry(entry.id, encryptEntry(entry))
            _syncState.value = DiarySyncState.Synced(System.currentTimeMillis())
        } catch (error: Exception) {
            _syncState.value = DiarySyncState.Failed(
                "已保存到本地，云端同步失败：${error.message ?: "网络错误"}",
            )
        }
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        store.deleteEntry(id)
        if (closed || !serverVerified) {
            return@withContext
        }
        try {
            remote.deleteEntry(id)
            _syncState.value = DiarySyncState.Synced(System.currentTimeMillis())
        } catch (error: Exception) {
            _syncState.value = DiarySyncState.Failed(
                "已从本地删除，云端同步失败：${error.message ?: "网络错误"}",
            )
        }
    }

    suspend fun draft(key: String): DiaryDraft? = store.draft(key)

    suspend fun saveDraft(draft: DiaryDraft) = store.saveDraft(draft)

    suspend fun deleteDraft(key: String) = store.deleteDraft(key)

    fun entry(id: String): DiaryEntry? = entries.value.firstOrNull { it.id == id }

    fun currentKeyText(): String = DiaryCrypto.encodeKey(key)

    fun keyCheck(): EncryptedBlob = localKeyCheck

    /**
     * Imports the old app's plaintext backup, de-duplicating by date + content,
     * then pushes the merged local store to the encrypted server backup.
     */
    suspend fun importOldBackup(text: String): OldImportResult =
        withContext(Dispatchers.IO) {
            val parsed = OldDiaryBackup.parse(text)
            // Preserve entries already backed up on the server (for example when
            // migrating on a device that already holds some server data).
            runCatching {
                val overview = remote.overview()
                if (
                    overview.keyCheck != null &&
                    DiaryCrypto.verifyKeyCheck(key, overview.keyCheck)
                ) {
                    val localIds = store.entries.value.map { it.id }.toHashSet()
                    store.addEntries(
                        overview.entries
                            .filter { it.clientId !in localIds }
                            .map { decryptRemote(it, key) },
                    )
                }
            }

            mutex.withLock {
                val seen = store.entries.value
                    .map { it.diaryDate to it.content }
                    .toMutableSet()
                val additions = mutableListOf<DiaryEntry>()
                var skipped = 0

                for (item in parsed) {
                    if (item.content.isBlank()) {
                        skipped += 1
                        continue
                    }
                    val marker = item.diaryDate to item.content
                    if (!seen.add(marker)) {
                        skipped += 1
                        continue
                    }
                    additions += DiaryEntry(
                        id = UUID.randomUUID().toString(),
                        diaryDate = item.diaryDate,
                        content = item.content,
                        tags = item.tags,
                        createdAt = item.createdAt,
                        updatedAt = item.updatedAt,
                    )
                }

                store.addEntries(additions)
                syncLocked()
                OldImportResult(imported = additions.size, skipped = skipped)
            }
        }

    /**
     * Re-encrypts the local store with an imported key. The imported key must
     * already have been verified against the server keyCheck.
     */
    suspend fun changeKey(
        newKey: ByteArray,
        newKeyCheck: EncryptedBlob,
        overview: DiaryOverview,
    ): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (
                overview.keyCheck != null &&
                !DiaryCrypto.verifyKeyCheck(newKey, overview.keyCheck)
            ) {
                _syncState.value = DiarySyncState.Failed(
                    "导入的密钥与服务器上的日记不匹配",
                )
                return@withLock false
            }

            // Keep server-only entries: decrypt them with the imported key and
            // merge them locally before re-encrypting everything.
            val localIds = store.entries.value.map { it.id }.toHashSet()
            val serverOnly = overview.entries
                .filter { it.clientId !in localIds }
                .map { decryptRemote(it, newKey) }
            store.addEntries(serverOnly)

            val old = key
            store.rekey(newKey)
            key = newKey.copyOf()
            localKeyCheck = newKeyCheck
            syncLocked()
            DiaryCrypto.wipe(old)
            true
        }
    }

    suspend fun close() = withContext(Dispatchers.IO) {
        closed = true
        mutex.withLock {
            store.close()
            DiaryCrypto.wipe(key)
        }
    }

    private suspend fun syncLocked() {
        _syncState.value = DiarySyncState.Syncing
        try {
            val overview = remote.overview()

            if (
                overview.keyCheck != null &&
                !DiaryCrypto.verifyKeyCheck(key, overview.keyCheck)
            ) {
                serverVerified = false
                _syncState.value = DiarySyncState.Failed(
                    "密钥与服务器上的日记不匹配，请在设置中导入正确的加密密钥",
                )
                return
            }

            if (overview.keyCheck == null) {
                remote.putVault(localKeyCheck)
            }
            serverVerified = true

            val local = store.entries.value
            if (local.isEmpty() && overview.entries.isNotEmpty()) {
                store.replaceAll(
                    overview.entries.map { decryptRemote(it, key) },
                )
            } else {
                pushAll(local)
                val localIds = local.map { it.id }.toHashSet()
                for (entry in overview.entries) {
                    if (entry.clientId !in localIds) {
                        remote.deleteEntry(entry.clientId)
                    }
                }
            }
            _syncState.value = DiarySyncState.Synced(System.currentTimeMillis())
        } catch (error: Exception) {
            _syncState.value = DiarySyncState.Failed(
                error.message ?: "云端同步失败，请稍后重试",
            )
        }
    }

    private suspend fun pushAll(local: List<DiaryEntry>) {
        for (chunk in local.chunked(UPLOAD_BATCH)) {
            remote.putEntries(
                chunk.map { entry ->
                    val blob = encryptEntry(entry)
                    DiaryEntryInput(
                        clientId = entry.id,
                        iv = blob.iv,
                        payload = blob.payload,
                    )
                },
            )
        }
    }

    private fun encryptEntry(entry: DiaryEntry): EncryptedBlob =
        DiaryCrypto.encryptToBlob(
            key,
            json.encodeToString(entry).toByteArray(),
        )

    private fun decryptRemote(
        entry: RemoteDiaryEntry,
        decryptionKey: ByteArray,
    ): DiaryEntry {
        val bytes = DiaryCrypto.decryptBlob(
            decryptionKey,
            EncryptedBlob(iv = entry.iv, payload = entry.payload),
        )
        val decoded = json.decodeFromString<DiaryEntry>(bytes.decodeToString())
        return if (decoded.id == entry.clientId) {
            decoded
        } else {
            decoded.copy(id = entry.clientId)
        }
    }

    private companion object {
        const val UPLOAD_BATCH = 10
    }
}