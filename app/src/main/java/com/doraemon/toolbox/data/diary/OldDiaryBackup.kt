package com.doraemon.toolbox.data.diary

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Reads the JSON produced by the old `com.example.diary` app
 * ("导出备份"): `{ version, exportedAt, entries: [...] }`.
 *
 * The old file is plaintext (it was exported by that app after unlocking), so
 * the UI warns the user to delete it after importing.
 */
object OldDiaryBackup {

    data class OldEntry(
        val diaryDate: Long,
        val content: String,
        val createdAt: Long,
        val updatedAt: Long,
        val tags: List<String>,
    )

    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): List<OldEntry> {
        val file = try {
            json.decodeFromString<BackupFile>(text.trim().trimStart('﻿'))
        } catch (error: Exception) {
            throw IllegalArgumentException("旧日记备份格式不正确", error)
        }
        val now = System.currentTimeMillis()
        return file.entries.map { entry ->
            val createdAt = entry.createdAt ?: now
            OldEntry(
                diaryDate = entry.diaryDate ?: createdAt,
                content = entry.content,
                createdAt = createdAt,
                updatedAt = entry.updatedAt ?: createdAt,
                tags = entry.tags
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct(),
            )
        }
    }

    @Serializable
    private data class BackupFile(
        val version: Int = 1,
        val entries: List<BackupEntry> = emptyList(),
    )

    @Serializable
    private data class BackupEntry(
        val diaryDate: Long? = null,
        val content: String = "",
        val createdAt: Long? = null,
        val updatedAt: Long? = null,
        val tags: List<String> = emptyList(),
        /** Present in v1 backups; no longer used. */
        val title: String? = null,
    )
}