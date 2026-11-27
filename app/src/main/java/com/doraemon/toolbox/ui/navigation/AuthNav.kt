package com.doraemon.toolbox.ui.navigation

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.doraemon.toolbox.data.auth.AuthGateway
import com.doraemon.toolbox.data.model.UserProfile
import com.doraemon.toolbox.ui.auth.AuthViewModel
import com.doraemon.toolbox.ui.auth.LoginScreen
import com.doraemon.toolbox.ui.auth.RegisterScreen

@Composable
fun AuthNav(
    gateway: AuthGateway,
    onLoggedIn: (UserProfile) -> Unit,
) {
    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = "login") {
        composable("login") {
            val authViewModel: AuthViewModel = viewModel(
                factory = authViewModelFactory(gateway),
            )
            LoginScreen(
                viewModel = authViewModel,
                onRegister = { navController.navigate("register") },
                onLoggedIn = onLoggedIn,
            )
        }

        composable("register") {
            val authViewModel: AuthViewModel = viewModel(
                factory = authViewModelFactory(gateway),
            )
            RegisterScreen(
                viewModel = authViewModel,
                onBack = { navController.popBackStack() },
                onLoggedIn = onLoggedIn,
            )
        }
    }
}

private fun authViewModelFactory(gateway: AuthGateway) = viewModelFactory {
    initializer { AuthViewModel(gateway) }
}