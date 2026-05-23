package com.portal.smartsightai.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.portal.smartsightai.camera.CameraScreen
import com.portal.smartsightai.ui.screens.HistoryScreen
import com.portal.smartsightai.ui.screens.ResultScreen
import com.portal.smartsightai.ui.viewmodel.MainViewModel


sealed class Screen(val route: String) {
    object Camera : Screen("camera")
    object Result : Screen("result/{imageId}") {
        fun passImageId(id: String) = "result/$id"
    }

    object History : Screen("history")
}

@Composable
fun AppNavigation(viewModel: MainViewModel) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = Screen.Camera.route
    ) {
        composable(Screen.Camera.route) {
            CameraScreen(
                modelManager = viewModel.modelManager,
                onImageCaptured = { bitmap ->
                    viewModel.captureAndAnalyze(bitmap)
                    navController.navigate(
                        Screen.Result.passImageId(
                            System.currentTimeMillis().toString()
                        )
                    )
                }
            )
        }

        composable(
            route = Screen.Result.route,
            arguments = listOf(navArgument("imageId") { type = NavType.StringType })
        ) { backStackEntry ->

            val imageId = backStackEntry.arguments?.getString("imageId") ?: ""

            ResultScreen(
                viewModel = viewModel,
                onNavigateBack = {navController.popBackStack()},
                onNavigateToHistory = {navController.navigate(Screen.History.route)}
            )
        }

        composable(Screen.History.route) {
            HistoryScreen(
                viewModel = viewModel,
                onNavigateBack = {navController.popBackStack()}
            )
        }
    }
}