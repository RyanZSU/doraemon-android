package com.doraemon.toolbox.di

import android.content.Context
import com.doraemon.toolbox.BuildConfig
import com.doraemon.toolbox.data.api.ApiClient
import com.doraemon.toolbox.data.attendance.AttendanceGateway
import com.doraemon.toolbox.data.attendance.AttendanceRepository
import com.doraemon.toolbox.data.attendance.FileAttendanceCache
import com.doraemon.toolbox.data.auth.AuthGateway
import com.doraemon.toolbox.data.auth.AuthRepository
import com.doraemon.toolbox.data.auth.SessionStore
import com.doraemon.toolbox.data.checkin.CheckinGateway
import com.doraemon.toolbox.data.checkin.CheckinRemoteRepository
import com.doraemon.toolbox.data.checkin.CheckinRepository
import com.doraemon.toolbox.data.checkin.FileCheckinStore
import com.doraemon.toolbox.data.diary.DiaryKeyStorage
import com.doraemon.toolbox.data.diary.DiaryRemoteRepository
import com.doraemon.toolbox.data.diary.DiarySessionManager
import java.io.File

/** Manual dependency container; small enough that Hilt would be overkill. */
class AppContainer(context: Context) {
    private val sessionStore = SessionStore(context)
    private val api = ApiClient.create(BuildConfig.API_BASE_URL)
    private val attendanceCache =
        FileAttendanceCache(File(context.filesDir, "attendance-cache.json"))

    val authRepository: AuthGateway = AuthRepository(api, sessionStore)
    val attendanceRepository: AttendanceGateway =
        AttendanceRepository(api, sessionStore, attendanceCache)

    /** Local-first household check-in data, backed up through `PUT /api/checkin`. */
    val checkinRepository: CheckinGateway = CheckinRepository(
        store = FileCheckinStore(File(context.filesDir, "checkin-data.json")),
        remote = CheckinRemoteRepository(api, sessionStore),
        currentUserId = { sessionStore.user()?.id },
    )

    val diarySession: DiarySessionManager = DiarySessionManager(
        appContext = context.applicationContext,
        remote = DiaryRemoteRepository(api, sessionStore),
        sessionStore = sessionStore,
        keyStore = DiaryKeyStorage(context),
    )
}