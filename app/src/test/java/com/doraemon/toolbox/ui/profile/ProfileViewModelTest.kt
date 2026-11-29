package com.doraemon.toolbox.ui.profile

import com.doraemon.toolbox.data.api.ApiException
import com.doraemon.toolbox.data.auth.AuthGateway
import com.doraemon.toolbox.data.model.UserProfile
import com.doraemon.toolbox.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val baseUser = UserProfile(
        id = "user-1",
        phone = "13800138000",
        nickname = "旧昵称",
        status = "active",
        createdAt = "2026-01-01T00:00:00.000Z",
    )

    @Test
    fun `updates the nickname and notifies the caller`() = runTest {
        val gateway = FakeGateway()
        val viewModel = ProfileViewModel(gateway)
        advanceUntilIdle()

        var updated: UserProfile? = null
        viewModel.updateNickname(
            nickname = "  新昵称  ",
            onSuccess = { updated = it },
            onError = { error -> throw AssertionError(error) },
        )
        advanceUntilIdle()

        assertEquals("新昵称", gateway.lastNickname)
        assertEquals("新昵称", updated?.nickname)
        assertEquals("新昵称", viewModel.state.value.user?.nickname)
        assertFalse(viewModel.state.value.updating)
    }

    @Test
    fun `reports a server error without leaving the screen stuck`() = runTest {
        val gateway = FakeGateway()
        gateway.updateError = ApiException(500, "服务端暂时不可用")
        val viewModel = ProfileViewModel(gateway)
        advanceUntilIdle()

        var message: String? = null
        viewModel.updateNickname(
            nickname = "新昵称",
            onSuccess = { throw AssertionError("should not succeed") },
            onError = { message = it },
        )
        advanceUntilIdle()

        assertEquals("服务端暂时不可用", message)
        assertFalse(viewModel.state.value.updating)
        assertEquals("旧昵称", viewModel.state.value.user?.nickname)
    }

    @Test
    fun `blank nicknames are rejected before calling the gateway`() = runTest {
        val gateway = FakeGateway()
        val viewModel = ProfileViewModel(gateway)
        advanceUntilIdle()

        var message: String? = null
        viewModel.updateNickname(
            nickname = "   ",
            onSuccess = { throw AssertionError("should not succeed") },
            onError = { message = it },
        )
        advanceUntilIdle()

        assertEquals("昵称不能为空", message)
        assertEquals(0, gateway.updateCalls)
    }

    private class FakeGateway : AuthGateway {
        private var user = UserProfile(
            id = "user-1",
            phone = "13800138000",
            nickname = "旧昵称",
            status = "active",
            createdAt = "2026-01-01T00:00:00.000Z",
        )
        var updateError: ApiException? = null
        var updateCalls = 0
        var lastNickname: String? = null

        override suspend fun restoreSession(): UserProfile = user

        override suspend fun refreshProfile(): UserProfile = user

        override suspend fun updateNickname(nickname: String): UserProfile {
            updateCalls += 1
            updateError?.let { throw it }
            lastNickname = nickname
            user = user.copy(nickname = nickname)
            return user
        }

        override suspend fun login(phone: String, password: String): UserProfile = user

        override suspend fun register(
            inviteCode: String,
            phone: String,
            password: String,
            nickname: String?,
        ): UserProfile = user

        override suspend fun signOut() = Unit
    }
}