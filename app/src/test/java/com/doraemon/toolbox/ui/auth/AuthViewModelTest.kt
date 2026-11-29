package com.doraemon.toolbox.ui.auth

import com.doraemon.toolbox.data.api.ApiException
import com.doraemon.toolbox.data.auth.AuthGateway
import com.doraemon.toolbox.data.model.UserProfile
import com.doraemon.toolbox.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val user = UserProfile(
        id = "user-1",
        phone = "13800138000",
        nickname = "亲戚",
        status = "active",
        createdAt = "2026-01-01T00:00:00.000Z",
    )

    private val gateway = FakeAuthGateway()

    @Test
    fun `login success clears loading and invokes the callback`() = runTest {
        val viewModel = AuthViewModel(gateway)
        var received: UserProfile? = null

        viewModel.login("13800138000", "secret123") { received = it }
        advanceUntilIdle()

        assertEquals(user, received)
        assertFalse(viewModel.uiState.value.loading)
        assertNull(viewModel.uiState.value.error)
        assertEquals(1, gateway.loginCalls)
    }

    @Test
    fun `invalid phone is rejected before calling the gateway`() = runTest {
        val viewModel = AuthViewModel(gateway)

        viewModel.login("123", "secret123") {}
        advanceUntilIdle()

        assertEquals("请输入正确的 11 位手机号", viewModel.uiState.value.error)
        assertEquals(0, gateway.loginCalls)
    }

    @Test
    fun `server error is shown to the user`() = runTest {
        gateway.loginError = ApiException(401, "手机号或密码错误")
        val viewModel = AuthViewModel(gateway)

        viewModel.login("13800138000", "secret123") {}
        advanceUntilIdle()

        assertEquals("手机号或密码错误", viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.loading)
    }

    @Test
    fun `registration normalizes the invite code and drops a blank nickname`() = runTest {
        val viewModel = AuthViewModel(gateway)

        viewModel.register(
            inviteCode = " abcd2345 ",
            phone = " 13800138000 ",
            password = "secret123",
            confirmPassword = "secret123",
            nickname = "   ",
        ) {}
        advanceUntilIdle()

        assertEquals("ABCD2345", gateway.lastInviteCode)
        assertEquals("13800138000", gateway.lastPhone)
        assertNull(gateway.lastNickname)
    }

    private class FakeAuthGateway : AuthGateway {
        var loginCalls = 0
        var loginError: ApiException? = null
        var lastInviteCode: String? = null
        var lastPhone: String? = null
        var lastNickname: String? = null

        private val user = UserProfile(
            id = "user-1",
            phone = "13800138000",
            nickname = "亲戚",
            status = "active",
            createdAt = "2026-01-01T00:00:00.000Z",
        )

        override suspend fun restoreSession(): UserProfile? = null

        override suspend fun refreshProfile(): UserProfile = user

        override suspend fun updateNickname(nickname: String): UserProfile =
            user.copy(nickname = nickname)

        override suspend fun login(phone: String, password: String): UserProfile {
            loginCalls += 1
            loginError?.let { throw it }
            return user
        }

        override suspend fun register(
            inviteCode: String,
            phone: String,
            password: String,
            nickname: String?,
        ): UserProfile {
            lastInviteCode = inviteCode
            lastPhone = phone
            lastNickname = nickname
            return user
        }

        override suspend fun signOut() = Unit
    }
}