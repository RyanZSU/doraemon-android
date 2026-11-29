package com.doraemon.toolbox.ui.diary

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doraemon.toolbox.data.diary.DiaryRepository
import com.doraemon.toolbox.data.model.DiaryDraft
import com.doraemon.toolbox.data.model.DiaryEntry
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class DiaryEditViewModel(
    private val repository: DiaryRepository,
    private val entryId: String?,
) : ViewModel() {

    var diaryDate by mutableStateOf(todayStartMillis())
        private set
    var content by mutableStateOf("")
        private set
    var loaded by mutableStateOf(entryId == null)
        private set
    var saving by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var existing: DiaryEntry? = null
    private var draftJob: Job? = null

    private val draftKey: String = entryId ?: NEW_DRAFT_KEY

    init {
        viewModelScope.launch {
            val draft = repository.draft(draftKey)
            val item = entryId?.let { repository.entry(it) }
            existing = item
            when {
                draft != null -> {
                    diaryDate = draft.diaryDate
                    content = draft.content
                }
                item != null -> {
                    diaryDate = item.diaryDate
                    content = item.content
                }
            }
            loaded = true
        }
    }

    fun onDateChange(value: Long) {
        diaryDate = value
        scheduleDraftSave()
    }

    fun onContentChange(value: String) {
        content = value
        scheduleDraftSave()
    }

    fun flushDraft(onDone: () -> Unit = {}) {
        if (!loaded) {
            onDone()
            return
        }
        draftJob?.cancel()
        viewModelScope.launch {
            persistDraft()
            onDone()
        }
    }

    fun save(onDone: () -> Unit) {
        if (saving) return
        if (content.isBlank()) {
            clearDraft()
            onDone()
            return
        }
        if (content.length > MAX_CONTENT_CHARS) {
            error = "单篇日记不能超过 $MAX_CONTENT_CHARS 字符"
            return
        }
        viewModelScope.launch {
            saving = true
            error = null
            val now = System.currentTimeMillis()
            // Tags are import-only now; editing preserves the imported ones.
            val tags = existing?.tags ?: emptyList()
            try {
                val entry = existing?.copy(
                    diaryDate = diaryDate,
                    content = content,
                    tags = tags,
                    updatedAt = now,
                ) ?: DiaryEntry(
                    id = UUID.randomUUID().toString(),
                    diaryDate = diaryDate,
                    content = content,
                    tags = tags,
                    createdAt = now,
                    updatedAt = now,
                )
                repository.save(entry)
                repository.deleteDraft(draftKey)
                saving = false
                onDone()
            } catch (exception: Exception) {
                saving = false
                error = exception.message ?: "保存失败"
            }
        }
    }

    fun delete(onDone: () -> Unit) {
        val entry = existing ?: return
        viewModelScope.launch {
            saving = true
            try {
                repository.delete(entry.id)
                repository.deleteDraft(draftKey)
                saving = false
                onDone()
            } catch (exception: Exception) {
                saving = false
                error = exception.message ?: "删除失败"
            }
        }
    }

    private fun scheduleDraftSave() {
        if (!loaded) return
        draftJob?.cancel()
        draftJob = viewModelScope.launch {
            delay(DRAFT_DEBOUNCE_MS)
            persistDraft()
        }
    }

    private suspend fun persistDraft() {
        if (!loaded) return
        try {
            if (content.isBlank()) {
                repository.deleteDraft(draftKey)
            } else {
                repository.saveDraft(
                    DiaryDraft(
                        key = draftKey,
                        diaryDate = diaryDate,
                        content = content,
                        tagsText = "",
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
            }
        } catch (_: Exception) {
            // Locked or closed store: the last successfully saved draft stays.
        }
    }

    private fun clearDraft() {
        draftJob?.cancel()
        viewModelScope.launch {
            runCatching { repository.deleteDraft(draftKey) }
        }
    }

    private companion object {
        const val NEW_DRAFT_KEY = "new"
        const val DRAFT_DEBOUNCE_MS = 600L
        const val MAX_CONTENT_CHARS = 200_000
    }
}