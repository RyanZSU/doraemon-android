package com.doraemon.toolbox.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.doraemon.toolbox.data.auth.AuthGateway
import com.doraemon.toolbox.data.model.UserProfile
import com.doraemon.toolbox.ui.home.HomeScreen
import com.doraemon.toolbox.ui.profile.ProfileScreen

@Composable
fun MainNav(
    gateway: AuthGateway,
    user: UserProfile,
    onSignOut: () -> Unit,
) {
    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = "home") {
        composable("home") {
            HomeScreen(
                user = user,
                onOpenProfile = { navController.navigate("profile") },
            )
        }

        composable("profile") {
            ProfileScreen(
                gateway = gateway,
                fallbackUser = user,
                onBack = { navController.popBackStack() },
                onSignOut = onSignOut,
            )
        }
    }
}