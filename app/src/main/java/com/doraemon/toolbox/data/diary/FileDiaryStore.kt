package com.doraemon.toolbox.data.diary

import com.doraemon.toolbox.data.model.DiaryDraft
import com.doraemon.toolbox.data.model.DiaryEntry
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Encrypted local diary storage: one AES-GCM file for entries and one for
 * drafts, both encrypted with the random diary key. `baseDir` is the app's
 * `filesDir` (a plain File so the store is JVM-testable).
 */
class FileDiaryStore(
    baseDir: File,
    userId: String,
    initialKey: ByteArray,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val dir = File(File(baseDir, "diary"), userId)
    private val entriesFile = File(dir, "entries.enc")
    private val draftsFile = File(dir, "drafts.enc")

    private val mutex = Mutex()
    private var key = initialKey.copyOf()
    private var opened = false

    private val _entries = MutableStateFlow<List<DiaryEntry>>(emptyList())
    val entries: StateFlow<List<DiaryEntry>> = _entries.asStateFlow()

    private var drafts = mutableMapOf<String, DiaryDraft>()

    suspend fun open() = withContext(Dispatchers.IO) {
        mutex.withLock {
            dir.mkdirs()
            val entryFile = readPayload(entriesFile)?.let { payload ->
                runCatching {
                    json.decodeFromString<EntryFile>(payload.decodeToString())
                }.getOrElse {
                    throw DiaryStoreException("本地日记文件损坏，无法读取")
                }
            } ?: EntryFile()
            val draftFile = readPayload(draftsFile)?.let { payload ->
                runCatching {
                    json.decodeFromString<DraftFile>(payload.decodeToString())
                }.getOrElse {
                    throw DiaryStoreException("本地草稿文件损坏，无法读取")
                }
            } ?: DraftFile()

            _entries.value = entryFile.entries.sortedWith(ENTRY_ORDER)
            drafts = draftFile.drafts.associateBy { it.key }.toMutableMap()
            opened = true
        }
    }

    suspend fun saveEntry(entry: DiaryEntry) {
        mutate { current ->
            current.filterNot { it.id == entry.id } + entry
        }
    }

    suspend fun deleteEntry(id: String) {
        mutate { current -> current.filterNot { it.id == id } }
    }

    suspend fun addEntries(items: List<DiaryEntry>): Int {
        if (items.isEmpty()) return 0
        mutate { current ->
            val byId = current.associateBy { it.id }.toMutableMap()
            items.forEach { byId[it.id] = it }
            byId.values.toList()
        }
        return items.size
    }

    suspend fun replaceAll(items: List<DiaryEntry>) {
        mutate { items }
    }

    suspend fun draft(key: String): DiaryDraft? = withContext(Dispatchers.IO) {
        mutex.withLock {
            checkOpen()
            drafts[key]
        }
    }

    suspend fun saveDraft(draft: DiaryDraft) = withContext(Dispatchers.IO) {
        mutex.withLock {
            checkOpen()
            drafts[draft.key] = draft
            persistDraftsLocked()
        }
    }

    suspend fun deleteDraft(key: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            checkOpen()
            if (drafts.remove(key) != null) {
                persistDraftsLocked()
            }
        }
    }

    /** Re-encrypts both files with a newly imported key. */
    suspend fun rekey(newKey: ByteArray) = withContext(Dispatchers.IO) {
        mutex.withLock {
            checkOpen()
            val old = key
            key = newKey.copyOf()
            try {
                persistEntriesLocked(_entries.value)
                persistDraftsLocked()
            } catch (error: Exception) {
                key = old
                runCatching { persistEntriesLocked(_entries.value) }
                throw error
            }
            DiaryCrypto.wipe(old)
        }
    }

    suspend fun close() = withContext(Dispatchers.IO) {
        mutex.withLock {
            opened = false
            DiaryCrypto.wipe(key)
            drafts.clear()
            _entries.value = emptyList()
        }
    }

    private suspend fun mutate(
        transform: (List<DiaryEntry>) -> List<DiaryEntry>,
    ) = withContext(Dispatchers.IO) {
        mutex.withLock {
            checkOpen()
            val updated = transform(_entries.value).sortedWith(ENTRY_ORDER)
            persistEntriesLocked(updated)
            _entries.value = updated
        }
    }

    private fun readPayload(file: File): ByteArray? {
        if (!file.exists() || file.length() == 0L) {
            return null
        }
        return try {
            val container = json.decodeFromString<Container>(file.readText())
            DiaryCrypto.decryptBlob(
                key,
                com.doraemon.toolbox.data.model.EncryptedBlob(
                    iv = container.iv,
                    payload = container.payload,
                ),
            )
        } catch (error: Exception) {
            throw DiaryStoreException("本地日记无法解密，可能使用了不同的密钥")
        }
    }

    private fun persistEntriesLocked(items: List<DiaryEntry>) {
        writePayload(
            entriesFile,
            json.encodeToString(EntryFile(entries = items)).toByteArray(),
        )
    }

    private fun persistDraftsLocked() {
        writePayload(
            draftsFile,
            json.encodeToString(DraftFile(drafts = drafts.values.toList())).toByteArray(),
        )
    }

    private fun writePayload(file: File, payload: ByteArray) {
        val blob = DiaryCrypto.encryptToBlob(key, payload)
        val text = json.encodeToString(
            Container(iv = blob.iv, payload = blob.payload),
        )
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, "${file.name}.tmp")
        temp.writeText(text)
        if (!temp.renameTo(file)) {
            file.writeText(text)
            temp.delete()
        }
    }

    private fun checkOpen() {
        if (!opened) {
            throw IllegalStateException("日记已锁定")
        }
    }

    @Serializable
    private data class EntryFile(
        val version: Int = 1,
        val entries: List<DiaryEntry> = emptyList(),
    )

    @Serializable
    private data class DraftFile(
        val version: Int = 1,
        val drafts: List<DiaryDraft> = emptyList(),
    )

    @Serializable
    private data class Container(
        val version: Int = 1,
        val iv: String,
        val payload: String,
    )

    private companion object {
        val ENTRY_ORDER: Comparator<DiaryEntry> =
            compareByDescending<DiaryEntry> { it.diaryDate }
                .thenByDescending { it.createdAt }
    }
}