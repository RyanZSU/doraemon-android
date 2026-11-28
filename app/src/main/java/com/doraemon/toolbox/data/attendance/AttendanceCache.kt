package com.doraemon.toolbox.data.attendance

import com.doraemon.toolbox.data.model.AttendanceMonth
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

interface AttendanceCacheStore {
    suspend fun read(key: String): AttendanceMonth?

    suspend fun write(key: String, month: AttendanceMonth)
}

/**
 * A small JSON file in the app's private storage. Entries are keyed by
 * "<userId>|<YYYY-MM>" so a different account on the same device can never see
 * another account's cached days. Only the most recent 24 months are kept.
 */
class FileAttendanceCache(private val file: File) : AttendanceCacheStore {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val mutex = Mutex()

    override suspend fun read(key: String): AttendanceMonth? =
        withContext(Dispatchers.IO) {
            mutex.withLock { readFile().months[key] }
        }

    override suspend fun write(key: String, month: AttendanceMonth) {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val months = readFile().months.toMutableMap()
                months[key] = month
                val pruned = months.entries
                    .sortedByDescending { it.key.substringAfterLast('|') }
                    .take(MAX_ENTRIES)
                    .associate { it.key to it.value }
                writeFile(CacheFile(pruned))
            }
        }
    }

    private fun readFile(): CacheFile {
        if (!file.exists()) {
            return CacheFile()
        }
        return runCatching {
            json.decodeFromString<CacheFile>(file.readText())
        }.getOrDefault(CacheFile())
    }

    private fun writeFile(cache: CacheFile) {
        val encoded = json.encodeToString(cache)
        val temp = File(file.parentFile, "${file.name}.tmp")
        temp.writeText(encoded)
        if (!temp.renameTo(file)) {
            file.writeText(encoded)
            temp.delete()
        }
    }

    private companion object {
        const val MAX_ENTRIES = 24
    }

    @Serializable
    private data class CacheFile(
        val months: Map<String, AttendanceMonth> = emptyMap(),
    )
}