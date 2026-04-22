package com.n2c.electronics.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.n2c.electronics.data.ConnectionState
import com.n2c.electronics.ui.screens.DeviceListScreen
import com.n2c.electronics.ui.screens.PermissionScreen
import com.n2c.electronics.ui.screens.SplashScreen
import com.n2c.electronics.ui.screens.WebViewScreen
import com.n2c.electronics.viewmodel.WifiViewModel

sealed class Screen(val route: String) {
    data object Splash : Screen("splash")
    data object Permissions : Screen("permissions")
    data object DeviceList : Screen("device_list")
    data object WebView : Screen("webview/{ssid}") {
        fun createRoute(ssid: String) = "webview/${ssid.replace("/", "_")}"
    }
}

@Composable
fun AppNavigation(navController: NavHostController = rememberNavController()) {
    val wifiViewModel: WifiViewModel = viewModel()

    NavHost(
        navController = navController,
        startDestination = Screen.Splash.route,
        enterTransition = { slideInHorizontally(tween(300)) { it / 3 } + fadeIn(tween(300)) },
        exitTransition = { slideOutHorizontally(tween(300)) { -it / 3 } + fadeOut(tween(300)) },
        popEnterTransition = { slideInHorizontally(tween(300)) { -it / 3 } + fadeIn(tween(300)) },
        popExitTransition = { slideOutHorizontally(tween(300)) { it / 3 } + fadeOut(tween(300)) }
    ) {
        composable(
            Screen.Splash.route,
            enterTransition = { EnterTransition.None },
            exitTransition = { fadeOut(tween(400)) }
        ) {
            SplashScreen(
                onSplashComplete = {
                    navController.navigate(Screen.Permissions.route) {
                        popUpTo(Screen.Splash.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.Permissions.route) {
            PermissionScreen(
                onPermissionsGranted = {
                    navController.navigate(Screen.DeviceList.route) {
                        popUpTo(Screen.Permissions.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.DeviceList.route) {
            DeviceListScreen(
                viewModel = wifiViewModel,
                onDeviceConnected = {
                    val state = wifiViewModel.connectionState.value
                    if (state is ConnectionState.Connected) {
                        navController.navigate(Screen.WebView.createRoute(state.ssid)) {
                            launchSingleTop = true
                        }
                    }
                }
            )
        }

        composable(
            route = Screen.WebView.route,
            arguments = listOf(navArgument("ssid") { type = NavType.StringType })
        ) { backStackEntry ->
            val ssid = backStackEntry.arguments?.getString("ssid")?.replace("_", "/") ?: ""
            WebViewScreen(
                viewModel = wifiViewModel,
                connectedSsid = ssid,
                onDisconnect = {
                    navController.navigate(Screen.DeviceList.route) {
                        popUpTo(Screen.DeviceList.route) { inclusive = true }
                    }
                }
            )
        }
    }
}
