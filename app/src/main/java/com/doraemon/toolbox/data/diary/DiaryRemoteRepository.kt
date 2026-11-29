package com.doraemon.toolbox.data.diary

import com.doraemon.toolbox.data.api.ApiException
import com.doraemon.toolbox.data.api.ApiExecutor
import com.doraemon.toolbox.data.api.DoraemonApi
import com.doraemon.toolbox.data.auth.SessionStore
import com.doraemon.toolbox.data.model.BulkDiaryEntriesBody
import com.doraemon.toolbox.data.model.DiaryEntryInput
import com.doraemon.toolbox.data.model.DiaryOverview
import com.doraemon.toolbox.data.model.EncryptedBlob

interface DiaryRemoteGateway {
    suspend fun overview(): DiaryOverview

    suspend fun putVault(keyCheck: EncryptedBlob)

    suspend fun putEntry(clientId: String, blob: EncryptedBlob)

    suspend fun putEntries(entries: List<DiaryEntryInput>)

    suspend fun deleteEntry(clientId: String)
}

class DiaryRemoteRepository(
    private val api: DoraemonApi,
    private val session: SessionStore,
) : DiaryRemoteGateway {

    override suspend fun overview(): DiaryOverview =
        ApiExecutor.run { api.diaryOverview(bearer()) }

    override suspend fun putVault(keyCheck: EncryptedBlob) {
        ApiExecutor.run { api.putDiaryVault(bearer(), keyCheck) }
    }

    override suspend fun putEntry(clientId: String, blob: EncryptedBlob) {
        ApiExecutor.run { api.putDiaryEntry(bearer(), clientId, blob) }
    }

    override suspend fun putEntries(entries: List<DiaryEntryInput>) {
        if (entries.isEmpty()) return
        ApiExecutor.run {
            api.putDiaryEntries(bearer(), BulkDiaryEntriesBody(entries))
        }
    }

    override suspend fun deleteEntry(clientId: String) {
        ApiExecutor.run { api.deleteDiaryEntry(bearer(), clientId) }
    }

    private suspend fun bearer(): String {
        val token = session.token()
            ?: throw ApiException(401, "登录已过期，请重新登录")
        return "Bearer $token"
    }
}