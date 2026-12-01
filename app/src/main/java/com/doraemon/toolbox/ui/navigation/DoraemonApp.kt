package com.doraemon.toolbox.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.doraemon.toolbox.di.AppContainer
import com.doraemon.toolbox.ui.session.SessionState
import com.doraemon.toolbox.ui.session.SessionViewModel
import kotlinx.coroutines.launch

@Composable
fun DoraemonApp(container: AppContainer) {
    val scope = rememberCoroutineScope()
    val sessionViewModel: SessionViewModel = viewModel(
        factory = viewModelFactory {
            initializer { SessionViewModel(container.authRepository) }
        },
    )
    val sessionState by sessionViewModel.state.collectAsStateWithLifecycle()

    when (val state = sessionState) {
        SessionState.Loading -> LoadingScreen()

        is SessionState.ConnectionError -> ConnectionErrorScreen(
            message = state.message,
            onRetry = { sessionViewModel.restore() },
        )

        SessionState.LoggedOut -> AuthNav(
            gateway = container.authRepository,
            onLoggedIn = { user -> sessionViewModel.onLoggedIn(user) },
        )

        is SessionState.LoggedIn -> MainNav(
            gateway = container.authRepository,
            attendance = container.attendanceRepository,
            checkin = container.checkinRepository,
            pomodoroController = container.pomodoroController,
            diarySession = container.diarySession,
            user = state.user,
            onUserUpdated = { user -> sessionViewModel.updateUser(user) },
            onSignOut = {
                scope.launch {
                    container.pomodoroController.pauseForSignOut()
                    container.diarySession.lock()
                    sessionViewModel.signOut()
                }
            },
        )
    }
}