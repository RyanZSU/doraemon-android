package com.doraemon.toolbox.data.api

import com.doraemon.toolbox.data.model.ApiEnvelope
import com.doraemon.toolbox.data.model.UserProfile
import java.io.IOException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import retrofit2.Response

class ApiExecutorTest {

    private val user = UserProfile(
        id = "user-1",
        phone = "13800138000",
        status = "active",
        createdAt = "2026-01-01T00:00:00.000Z",
    )

    private val jsonMediaType = "application/json".toMediaType()

    @Test
    fun `unwraps a successful envelope`() = runTest {
        val result = ApiExecutor.run {
            Response.success(ApiEnvelope(code = 0, message = "ok", data = user))
        }

        assertEquals(user, result)
    }

    @Test
    fun `treats a non-zero body code as an error`() = runTest {
        try {
            ApiExecutor.run {
                Response.success(
                    ApiEnvelope<Unit>(code = 400, message = "邀请码无效", data = null),
                )
            }
            fail("expected ApiException")
        } catch (error: ApiException) {
            assertEquals(400, error.code)
            assertEquals("邀请码无效", error.message)
        }
    }

    @Test
    fun `uses the server message from an HTTP error envelope`() = runTest {
        val body = """
            {"code":401,"message":"手机号或密码错误","data":null}
        """.trimIndent().toResponseBody(jsonMediaType)

        try {
            ApiExecutor.run<UserProfile> { Response.error(401, body) }
            fail("expected ApiException")
        } catch (error: ApiException) {
            assertEquals(401, error.code)
            assertEquals("手机号或密码错误", error.message)
        }
    }

    @Test
    fun `falls back to a readable message for a non-JSON 5xx`() = runTest {
        val body = "upstream unavailable".toResponseBody(jsonMediaType)

        try {
            ApiExecutor.run<UserProfile> { Response.error(500, body) }
            fail("expected ApiException")
        } catch (error: ApiException) {
            assertEquals(500, error.code)
            assertEquals("服务端暂时不可用，请稍后重试", error.message)
        }
    }

    @Test
    fun `maps IO failures to code -1`() = runTest {
        try {
            ApiExecutor.run<UserProfile> { throw IOException("offline") }
            fail("expected ApiException")
        } catch (error: ApiException) {
            assertEquals(-1, error.code)
            assertEquals("无法连接服务器，请检查网络", error.message)
        }
    }

    @Test
    fun `maps serialization failures to code -1`() = runTest {
        try {
            ApiExecutor.run<UserProfile> { throw SerializationException("bad json") }
            fail("expected ApiException")
        } catch (error: ApiException) {
            assertEquals(-1, error.code)
            assertEquals("服务端响应格式异常", error.message)
        }
    }
}