package com.doraemon.toolbox.data.attendance

import com.doraemon.toolbox.data.api.ApiException
import com.doraemon.toolbox.data.api.ApiExecutor
import com.doraemon.toolbox.data.api.DoraemonApi
import com.doraemon.toolbox.data.auth.SessionStore
import com.doraemon.toolbox.data.model.AttendanceMonth
import com.doraemon.toolbox.data.model.UpdateAttendanceRequest

interface AttendanceGateway {
    /** Locally cached month, or null when this user/month has never been loaded. */
    suspend fun cachedMonth(month: String): AttendanceMonth?

    suspend fun month(month: String): AttendanceMonth

    suspend fun setDay(date: String, status: String): AttendanceMonth

    suspend fun resetDay(date: String): AttendanceMonth
}

class AttendanceRepository(
    private val api: DoraemonApi,
    private val session: SessionStore,
    private val cache: AttendanceCacheStore,
) : AttendanceGateway {

    override suspend fun cachedMonth(month: String): AttendanceMonth? =
        cacheKey(month)?.let { key ->
            runCatching { cache.read(key) }.getOrNull()
        }

    override suspend fun month(month: String): AttendanceMonth {
        val data = ApiExecutor.run { api.attendanceMonth(bearer(), month) }
        remember(data)
        return data
    }

    override suspend fun setDay(date: String, status: String): AttendanceMonth {
        val data = ApiExecutor.run {
            api.setAttendance(bearer(), date, UpdateAttendanceRequest(status))
        }
        remember(data)
        return data
    }

    override suspend fun resetDay(date: String): AttendanceMonth {
        val data = ApiExecutor.run { api.resetAttendance(bearer(), date) }
        remember(data)
        return data
    }

    /** Cache failures must never fail the request the user is waiting for. */
    private suspend fun remember(data: AttendanceMonth) {
        val key = cacheKey(data.month) ?: return
        runCatching { cache.write(key, data) }
    }

    private suspend fun cacheKey(month: String): String? =
        session.user()?.id?.let { userId -> "$userId|$month" }

    private suspend fun bearer(): String {
        val token = session.token()
            ?: throw ApiException(401, "登录已过期，请重新登录")
        return "Bearer $token"
    }
}