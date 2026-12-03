package com.postpole.dartlane.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.postpole.dartlane.ui.game.GameScreen
import com.postpole.dartlane.ui.levels.LevelsScreen
import com.postpole.dartlane.ui.pro.ProScreen
import com.postpole.dartlane.ui.settings.SettingsScreen

object Routes {
    const val LEVELS = "levels"
    const val GAME = "game/{levelId}"
    const val SETTINGS = "settings"
    const val PRO = "pro"

    fun game(levelId: String) = "game/$levelId"
}

@Composable
fun AppNavHost(
    onScreen: (String) -> Unit = {},
    settingsScreen: @Composable (onBack: () -> Unit, onOpenPro: () -> Unit) -> Unit = { onBack, onOpenPro ->
        SettingsScreen(onBack = onBack, onOpenPro = onOpenPro)
    },
) {
    val navController = rememberNavController()
    DisposableEffect(navController) {
        val listener = NavController.OnDestinationChangedListener { _, destination, _ ->
            destination.route?.let(onScreen)
        }
        navController.addOnDestinationChangedListener(listener)
        onDispose { navController.removeOnDestinationChangedListener(listener) }
    }
    NavHost(navController = navController, startDestination = Routes.LEVELS) {
        composable(Routes.LEVELS) {
            LevelsScreen(onOpenSettings = { navController.navigate(Routes.SETTINGS) })
        }
        composable(
            Routes.GAME,
            arguments = listOf(navArgument("levelId") { type = NavType.StringType }),
        ) { entry ->
            GameScreen(
                levelId = entry.arguments?.getString("levelId").orEmpty(),
                onBack = { navController.popBackStack() },
            )
        }
        composable(Routes.SETTINGS) {
            settingsScreen(
                { navController.popBackStack() },
                { navController.navigate(Routes.PRO) },
            )
        }
        composable(Routes.PRO) {
            ProScreen(onBack = { navController.popBackStack() })
        }
    }
}
