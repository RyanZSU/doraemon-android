package com.doraemon.toolbox.data.auth

import com.doraemon.toolbox.data.model.UserProfile

/** Contract used by the ViewModels; lets tests substitute a fake. */
interface AuthGateway {
    /** Returns null when there is no token or the session is no longer valid. */
    suspend fun restoreSession(): UserProfile?

    suspend fun refreshProfile(): UserProfile

    suspend fun updateNickname(nickname: String): UserProfile

    suspend fun login(phone: String, password: String): UserProfile

    suspend fun register(
        inviteCode: String,
        phone: String,
        password: String,
        nickname: String?,
    ): UserProfile

    suspend fun signOut()
}