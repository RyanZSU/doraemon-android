package com.doraemon.toolbox.data.pomodoro

import com.doraemon.toolbox.data.api.ApiException
import com.doraemon.toolbox.data.api.ApiExecutor
import com.doraemon.toolbox.data.api.DoraemonApi
import com.doraemon.toolbox.data.auth.SessionStore

interface PomodoroRemoteGateway {
    /** The cloud backup, or null when the account has never uploaded one. */
    suspend fun fetch(ownerUserId: String): PomodoroRemoteSnapshot?

    suspend fun upload(
        ownerUserId: String,
        payload: PomodoroBackupPayload,
    ): PomodoroRemoteSnapshot
}

class PomodoroRemoteRepository(
    private val api: DoraemonApi,
    private val session: SessionStore,
) : PomodoroRemoteGateway {

    override suspend fun fetch(ownerUserId: String): PomodoroRemoteSnapshot? {
        val snapshot = ApiExecutor.run { api.pomodoroBackup(bearer(ownerUserId)) }
        return snapshot.takeIf { it.exists && it.data != null }
    }

    override suspend fun upload(
        ownerUserId: String,
        payload: PomodoroBackupPayload,
    ): PomodoroRemoteSnapshot {
        val result = ApiExecutor.run {
            api.savePomodoroBackup(
                bearer(ownerUserId),
                SavePomodoroBackupRequest(
                    data = payload,
                    exportedAt = System.currentTimeMillis(),
                ),
            )
        }
        return PomodoroRemoteSnapshot(
            exists = true,
            data = payload,
            updatedAt = result.updatedAt,
        )
    }

    /** A queued upload must not follow the device into another account. */
    private suspend fun bearer(ownerUserId: String): String {
        val user = session.user()
        if (user?.id != ownerUserId) {
            throw ApiException(401, "登录账号已切换")
        }
        val token = session.token() ?: throw ApiException(401, "登录已过期，请重新登录")
        return "Bearer $token"
    }
}