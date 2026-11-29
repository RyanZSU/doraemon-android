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
import com.doraemon.toolbox.data.diary.DiarySessionManager
import com.doraemon.toolbox.data.model.UserProfile
import com.doraemon.toolbox.ui.attendance.AttendanceScreen
import com.doraemon.toolbox.ui.attendance.AttendanceViewModel
import com.doraemon.toolbox.ui.diary.DiaryFlow
import com.doraemon.toolbox.ui.home.HomeScreen
import com.doraemon.toolbox.ui.profile.ProfileScreen

@Composable
fun MainNav(
    gateway: AuthGateway,
    attendance: AttendanceGateway,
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
                onOpenDiary = { navController.navigate("diary") },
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