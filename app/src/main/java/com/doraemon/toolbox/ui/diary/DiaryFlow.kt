package com.doraemon.toolbox.ui.diary

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.doraemon.toolbox.data.diary.DiaryRepository
import com.doraemon.toolbox.data.diary.DiarySessionManager
import com.doraemon.toolbox.data.diary.DiarySessionState
import kotlinx.coroutines.launch

@Composable
fun DiaryFlow(
    session: DiarySessionManager,
    onExit: () -> Unit,
) {
    val state by session.state.collectAsStateWithLifecycle()
    val activity = LocalContext.current as? FragmentActivity
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        session.prepare()
    }
    DisposableEffect(Unit) {
        onDispose { session.lock() }
    }

    when (val current = state) {
        DiarySessionState.Idle,
        DiarySessionState.Checking,
        -> DiaryLoadingScreen()

        DiarySessionState.Locked -> DiaryLockScreen(
            activity = activity,
            onUnlock = { act, onError -> session.unlock(act, onError) },
            onImport = { act, key, onError ->
                session.importKeyFromLock(act, key, onError)
            },
            onBack = onExit,
        )

        DiarySessionState.NeedsSetup -> DiarySetupScreen(
            activity = activity,
            onActivate = { act, key, onError ->
                session.activateNewKey(act, key, onError)
            },
            onImport = { act, key, onError ->
                session.importKeyFromLock(act, key, onError)
            },
            onBack = onExit,
        )

        DiarySessionState.NeedsKeyImport -> DiaryImportKeyScreen(
            activity = activity,
            onImport = { act, key, onError ->
                session.importKeyFromLock(act, key, onError)
            },
            onBack = onExit,
        )

        is DiarySessionState.Error -> DiaryErrorScreen(
            message = current.message,
            onRetry = { scope.launch { session.prepare() } },
            onBack = onExit,
        )

        is DiarySessionState.Unlocked -> DiaryNavHost(
            session = session,
            repository = current.repository,
            onExit = onExit,
        )
    }
}

@Composable
private fun DiaryNavHost(
    session: DiarySessionManager,
    repository: DiaryRepository,
    onExit: () -> Unit,
) {
    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = "list") {
        composable("list") {
            DiaryListScreen(
                repository = repository,
                onExit = onExit,
                onCreate = { navController.navigate("edit/new") },
                onOpen = { id -> navController.navigate("edit/$id") },
                onOpenSettings = { navController.navigate("settings") },
                onLock = { session.lock() },
            )
        }

        composable("edit/{entryId}") { backStackEntry ->
            val entryId = backStackEntry.arguments?.getString("entryId")
            DiaryEditScreen(
                repository = repository,
                entryId = entryId?.takeIf { it != "new" },
                onBack = { navController.popBackStack() },
            )
        }

        composable("settings") {
            DiarySettingsScreen(
                session = session,
                repository = repository,
                onBack = { navController.popBackStack() },
                onLock = { session.lock() },
            )
        }
    }
}