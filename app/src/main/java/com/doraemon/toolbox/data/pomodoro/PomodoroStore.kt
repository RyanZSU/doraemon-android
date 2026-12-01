package com.doraemon.toolbox.data.pomodoro

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

interface PomodoroStore {
    suspend fun read(userId: String): StoredPomodoro?

    suspend fun write(userId: String, stored: StoredPomodoro)
}

/**
 * Local-only JSON file, keyed by account id. Mirrors `FileCheckinStore`: one
 * document per user, atomic replace, corrupt files degrade to empty.
 */
class FilePomodoroStore(private val file: File) : PomodoroStore {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val mutex = Mutex()

    override suspend fun read(userId: String): StoredPomodoro? =
        withContext(Dispatchers.IO) {
            mutex.withLock { readFile().users[userId] }
        }

    override suspend fun write(userId: String, stored: StoredPomodoro) {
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
        val users: Map<String, StoredPomodoro> = emptyMap(),
    )
}