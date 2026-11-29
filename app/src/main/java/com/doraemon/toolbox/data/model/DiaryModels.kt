package com.doraemon.toolbox.data.model

import kotlinx.serialization.Serializable

/** One diary entry. `diaryDate` is UTC midnight millis, matching the old app. */
@Serializable
data class DiaryEntry(
    val id: String,
    val diaryDate: Long,
    val content: String,
    val tags: List<String> = emptyList(),
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
data class DiaryDraft(
    /** "new" for a not-yet-saved entry, otherwise the entry id. */
    val key: String,
    val diaryDate: Long,
    val content: String,
    val tagsText: String,
    val updatedAt: Long,
)

@Serializable
data class EncryptedBlob(
    val iv: String,
    val payload: String,
)

@Serializable
data class RemoteDiaryEntry(
    val clientId: String,
    val iv: String,
    val payload: String,
    val updatedAt: String? = null,
)

@Serializable
data class DiaryOverview(
    val keyCheck: EncryptedBlob? = null,
    val entries: List<RemoteDiaryEntry> = emptyList(),
)

@Serializable
data class DiaryEntryInput(
    val clientId: String,
    val iv: String,
    val payload: String,
)

@Serializable
data class BulkDiaryEntriesBody(val entries: List<DiaryEntryInput>)

@Serializable
data class DiaryVaultResult(val keyCheck: EncryptedBlob? = null)

@Serializable
data class DiaryUpsertResult(val clientId: String? = null)

@Serializable
data class DiaryBulkResult(val count: Int = 0)

@Serializable
data class DiaryDeleteResult(val deleted: Boolean = false)