package com.doraemon.toolbox.data.api

import com.doraemon.toolbox.data.model.ApiEnvelope
import java.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import retrofit2.Response

/**
 * Unwraps the backend envelope. Success is `HTTP 2xx && code == 0`; every other
 * outcome becomes an [ApiException] carrying the server's code/message.
 */
object ApiExecutor {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun <T> run(call: suspend () -> Response<ApiEnvelope<T>>): T {
        val response = try {
            call()
        } catch (error: IOException) {
            throw ApiException(-1, "无法连接服务器，请检查网络")
        } catch (error: SerializationException) {
            throw ApiException(-1, "服务端响应格式异常")
        }

        val envelope = response.body()
        if (response.isSuccessful) {
            if (envelope != null && envelope.code == 0 && envelope.data != null) {
                return envelope.data
            }
            if (envelope != null && envelope.code != 0) {
                throw ApiException(envelope.code, envelope.message)
            }
            throw ApiException(-1, "服务端响应为空")
        }

        val errorEnvelope = parseErrorEnvelope(response.errorBody()?.string())
        throw ApiException(
            errorEnvelope?.first ?: response.code(),
            errorEnvelope?.second ?: fallbackMessage(response.code()),
        )
    }

    private fun parseErrorEnvelope(raw: String?): Pair<Int, String>? {
        if (raw.isNullOrBlank()) {
            return null
        }
        return runCatching {
            val element = json.parseToJsonElement(raw) as JsonObject
            val code = element["code"]?.jsonPrimitive?.intOrNull
                ?: return@runCatching null
            val message = element["message"]?.jsonPrimitive?.contentOrNull
                ?: return@runCatching null
            code to message
        }.getOrNull()
    }

    private fun fallbackMessage(code: Int): String = when {
        code == 401 -> "登录已过期，请重新登录"
        code == 403 -> "没有访问权限"
        code == 404 -> "接口不存在，请检查服务地址"
        code >= 500 -> "服务端暂时不可用，请稍后重试"
        else -> "请求失败，请稍后重试"
    }
}