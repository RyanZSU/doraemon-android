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
import com.doraemon.toolbox.data.pomodoro.FilePomodoroStore
import com.doraemon.toolbox.data.pomodoro.PomodoroController
import com.doraemon.toolbox.data.pomodoro.PomodoroGateway
import com.doraemon.toolbox.data.pomodoro.PomodoroRemoteRepository
import com.doraemon.toolbox.data.pomodoro.PomodoroRepository
import com.doraemon.toolbox.system.pomodoro.AndroidPomodoroNotifier
import com.doraemon.toolbox.system.pomodoro.PomodoroAlarmScheduler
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

    val pomodoroRepository: PomodoroGateway = PomodoroRepository(
        store = FilePomodoroStore(File(context.filesDir, "pomodoro-data.json")),
        remote = PomodoroRemoteRepository(api, sessionStore),
        userIdProvider = { sessionStore.user()?.id },
    )

    private val pomodoroScheduler =
        PomodoroAlarmScheduler(context.applicationContext)
    private val pomodoroNotifier =
        AndroidPomodoroNotifier(context.applicationContext)

    val pomodoroController: PomodoroController = PomodoroController(
        gateway = pomodoroRepository,
        scheduler = pomodoroScheduler,
        notifier = pomodoroNotifier,
    )
}