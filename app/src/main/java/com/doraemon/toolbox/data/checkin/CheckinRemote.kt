package com.doraemon.toolbox.data.checkin

import com.doraemon.toolbox.data.api.ApiException
import com.doraemon.toolbox.data.api.ApiExecutor
import com.doraemon.toolbox.data.api.DoraemonApi
import com.doraemon.toolbox.data.auth.SessionStore
import kotlinx.serialization.Serializable

/** `GET /checkin` returns this; `exists == false` means the account has no backup yet. */
@Serializable
data class CheckinRemoteSnapshot(
    val exists: Boolean = false,
    val data: CheckinData? = null,
    val updatedAt: String? = null,
)

@Serializable
data class SaveCheckinBackupRequest(
    val data: CheckinData,
    val exportedAt: Long,
)

@Serializable
data class SaveCheckinBackupResult(
    val updatedAt: String,
)

interface CheckinRemoteGateway {
    /** The cloud backup, or null when the account has never uploaded one. */
    suspend fun fetch(ownerUserId: String): CheckinRemoteSnapshot?

    suspend fun upload(ownerUserId: String, data: CheckinData): CheckinRemoteSnapshot
}

class CheckinRemoteRepository(
    private val api: DoraemonApi,
    private val session: SessionStore,
) : CheckinRemoteGateway {

    override suspend fun fetch(ownerUserId: String): CheckinRemoteSnapshot? {
        val snapshot = ApiExecutor.run { api.checkinBackup(bearer(ownerUserId)) }
        return snapshot.takeIf { it.exists && it.data != null }
    }

    override suspend fun upload(
        ownerUserId: String,
        data: CheckinData,
    ): CheckinRemoteSnapshot {
        val result = ApiExecutor.run {
            api.saveCheckinBackup(
                bearer(ownerUserId),
                SaveCheckinBackupRequest(data = data, exportedAt = System.currentTimeMillis()),
            )
        }
        return CheckinRemoteSnapshot(exists = true, data = data, updatedAt = result.updatedAt)
    }

    /**
     * A queued upload must not follow the device into another account, so the
     * owner captured when the snapshot was read is checked against the current
     * session before sending anything.
     */
    private suspend fun bearer(ownerUserId: String): String {
        val user = session.user()
        if (user?.id != ownerUserId) {
            throw ApiException(401, "登录账号已切换")
        }
        val token = session.token() ?: throw ApiException(401, "登录已过期，请重新登录")
        return "Bearer $token"
    }
}