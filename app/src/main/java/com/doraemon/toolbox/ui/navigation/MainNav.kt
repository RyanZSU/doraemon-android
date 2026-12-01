package com.doraemon.toolbox.ui.navigation

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.doraemon.toolbox.data.attendance.AttendanceGateway
import com.doraemon.toolbox.data.auth.AuthGateway
import com.doraemon.toolbox.data.checkin.CheckinGateway
import com.doraemon.toolbox.data.diary.DiarySessionManager
import com.doraemon.toolbox.data.model.UserProfile
import com.doraemon.toolbox.data.pomodoro.PomodoroController
import com.doraemon.toolbox.ui.attendance.AttendanceScreen
import com.doraemon.toolbox.ui.attendance.AttendanceViewModel
import com.doraemon.toolbox.ui.checkin.CheckinScreen
import com.doraemon.toolbox.ui.checkin.CheckinViewModel
import com.doraemon.toolbox.ui.diary.DiaryFlow
import com.doraemon.toolbox.ui.home.HomeScreen
import com.doraemon.toolbox.ui.pomodoro.PomodoroScreen
import com.doraemon.toolbox.ui.pomodoro.PomodoroViewModel
import com.doraemon.toolbox.ui.profile.ProfileScreen

@Composable
fun MainNav(
    gateway: AuthGateway,
    attendance: AttendanceGateway,
    checkin: CheckinGateway,
    pomodoroController: PomodoroController,
    diarySession: DiarySessionManager,
    user: UserProfile,
    onUserUpdated: (UserProfile) -> Unit,
    onSignOut: () -> Unit,
) {
    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = "home") {
        composable("home") {
            HomeScreen(
                user = user,
                onOpenProfile = { navController.navigate("profile") },
                onOpenAttendance = { navController.navigate("attendance") },
                onOpenCheckin = { navController.navigate("checkin") },
                onOpenPomodoro = { navController.navigate("pomodoro") },
                onOpenDiary = { navController.navigate("diary") },
            )
        }

        composable("pomodoro") {
            val pomodoroViewModel: PomodoroViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        PomodoroViewModel(pomodoroController, user.id)
                    }
                },
            )
            PomodoroScreen(
                viewModel = pomodoroViewModel,
                onBack = { navController.popBackStack() },
            )
        }

        composable("checkin") {
            val checkinViewModel: CheckinViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        CheckinViewModel(checkin)
                    }
                },
            )
            CheckinScreen(
                viewModel = checkinViewModel,
                onBack = { navController.popBackStack() },
            )
        }

        composable("diary") {
            DiaryFlow(
                session = diarySession,
                onExit = { navController.popBackStack() },
            )
        }

        composable("attendance") {
            val attendanceViewModel: AttendanceViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        AttendanceViewModel(attendance, onSessionExpired = onSignOut)
                    }
                },
            )
            AttendanceScreen(
                viewModel = attendanceViewModel,
                onBack = { navController.popBackStack() },
            )
        }

        composable("profile") {
            ProfileScreen(
                gateway = gateway,
                fallbackUser = user,
                onBack = { navController.popBackStack() },
                onSignOut = onSignOut,
                onProfileUpdated = onUserUpdated,
            )
        }
    }
}