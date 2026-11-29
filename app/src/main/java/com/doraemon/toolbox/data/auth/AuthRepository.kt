package com.doraemon.toolbox.data.auth

import com.doraemon.toolbox.data.api.ApiException
import com.doraemon.toolbox.data.api.ApiExecutor
import com.doraemon.toolbox.data.api.DoraemonApi
import com.doraemon.toolbox.data.model.PasswordLoginRequest
import com.doraemon.toolbox.data.model.RegisterRequest
import com.doraemon.toolbox.data.model.UpdateProfileRequest
import com.doraemon.toolbox.data.model.UserProfile

class AuthRepository(
    private val api: DoraemonApi,
    private val store: SessionStore,
) : AuthGateway {

    override suspend fun restoreSession(): UserProfile? {
        val token = store.token() ?: return null

        return try {
            val user = ApiExecutor.run { api.me(bearer(token)) }
            if (user.status != "active") {
                store.clear()
                null
            } else {
                store.saveUser(user)
                user
            }
        } catch (error: ApiException) {
            // Only an authentication/authorization/URL problem clears the
            // session. Network and 5xx errors keep the token so the user can
            // retry without logging in again.
            if (error.code == 401 || error.code == 403 || error.code == 404) {
                store.clear()
                null
            } else {
                throw error
            }
        }
    }

    override suspend fun refreshProfile(): UserProfile {
        val token = store.token() ?: throw ApiException(401, "尚未登录")
        val user = ApiExecutor.run { api.me(bearer(token)) }
        store.saveUser(user)
        return user
    }

    override suspend fun updateNickname(nickname: String): UserProfile {
        val token = store.token() ?: throw ApiException(401, "尚未登录")
        val user = ApiExecutor.run {
            api.updateProfile(bearer(token), UpdateProfileRequest(nickname))
        }
        store.saveUser(user)
        return user
    }

    override suspend fun login(phone: String, password: String): UserProfile {
        val result = ApiExecutor.run {
            api.passwordLogin(PasswordLoginRequest(phone = phone, password = password))
        }
        store.save(result)
        return result.user
    }

    override suspend fun register(
        inviteCode: String,
        phone: String,
        password: String,
        nickname: String?,
    ): UserProfile {
        val result = ApiExecutor.run {
            api.register(
                RegisterRequest(
                    inviteCode = inviteCode,
                    phone = phone,
                    password = password,
                    nickname = nickname?.takeIf { it.isNotBlank() },
                ),
            )
        }
        store.save(result)
        return result.user
    }

    override suspend fun signOut() {
        store.clear()
    }

    private fun bearer(token: String): String = "Bearer $token"
}