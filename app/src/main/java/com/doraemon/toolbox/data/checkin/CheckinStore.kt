package com.doraemon.toolbox.data.checkin

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * One account's local document plus a local-only sync marker.
 *
 * [pendingRemoteRestore] is set when the first launch happened offline and a
 * fresh seed was created. Until a later fetch proves whether the cloud has a
 * backup, that seed must not be uploaded, or it would overwrite real data.
 */
@Serializable
data class StoredCheckin(
    val data: CheckinData = CheckinData(),
    val pendingRemoteRestore: Boolean = false,
)

interface CheckinStore {
    suspend fun read(userId: String): StoredCheckin?

    suspend fun write(userId: String, stored: StoredCheckin)
}

/**
 * Local-only JSON file, keyed by account id. Two accounts signed in on the
 * same device can never see one another's kids, because the whole document is
 * split by `userId`.
 */
class FileCheckinStore(private val file: File) : CheckinStore {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val mutex = Mutex()

    override suspend fun read(userId: String): StoredCheckin? =
        withContext(Dispatchers.IO) {
            mutex.withLock { readFile().users[userId] }
        }

    override suspend fun write(userId: String, stored: StoredCheckin) {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val users = readFile().users.toMutableMap()
                users[userId] = stored
                writeFile(StoreFile(users))
            }
        }
    }

    private fun readFile(): StoreFile {
        if (!file.exists()) {
            return StoreFile()
        }
        return runCatching {
            json.decodeFromString<StoreFile>(file.readText())
        }.getOrDefault(StoreFile())
    }

    private fun writeFile(content: StoreFile) {
        val encoded = json.encodeToString(content)
        val temp = File(file.parentFile, "${file.name}.tmp")
        temp.writeText(encoded)
        if (!temp.renameTo(file)) {
            file.writeText(encoded)
            temp.delete()
        }
    }

    @Serializable
    private data class StoreFile(
        val users: Map<String, StoredCheckin> = emptyMap(),
    )
}