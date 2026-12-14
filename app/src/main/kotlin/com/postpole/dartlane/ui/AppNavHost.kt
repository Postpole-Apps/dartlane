package com.postpole.dartlane.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.postpole.dartlane.billing.ProCatalog
import com.postpole.dartlane.ui.game.GameScreen
import com.postpole.dartlane.ui.levels.LevelsScreen
import com.postpole.dartlane.ui.pro.ProScreen
import com.postpole.dartlane.ui.settings.SettingsScreen

object Routes {
    const val LEVELS = "levels"
    const val GAME = "game/{level}"
    const val SETTINGS = "settings"
    const val PRO = "pro"

    fun game(level: Int) = "game/$level"
}

@Composable
fun AppNavHost(
    onScreen: (String) -> Unit = {},
    levelsScreen: @Composable (onOpenSettings: () -> Unit, onOpenLevel: (Int) -> Unit) -> Unit = { onSettings, onLevel ->
        LevelsScreen(onOpenSettings = onSettings, onOpenLevel = onLevel)
    },
    settingsScreen: @Composable (onBack: () -> Unit, onOpenPro: () -> Unit) -> Unit = { onBack, onOpenPro ->
        SettingsScreen(onBack = onBack, onOpenPro = onOpenPro)
    },
    proEnabled: Boolean = ProCatalog.ENABLED,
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
            levelsScreen(
                { navController.navigate(Routes.SETTINGS) },
                { level -> navController.navigate(Routes.game(level)) },
            )
        }
        composable(
            Routes.GAME,
            arguments = listOf(navArgument("level") { type = NavType.IntType }),
        ) { entry ->
            GameScreen(
                level = entry.arguments?.getInt("level") ?: 1,
                onBack = { navController.popBackStack() },
                onNext = { next ->
                    navController.navigate(Routes.game(next)) {
                        popUpTo(Routes.GAME) { inclusive = true }
                    }
                },
            )
        }
        composable(Routes.SETTINGS) {
            settingsScreen(
                { navController.popBackStack() },
                // Only Pro entry point; a no-op while the Pro offer is switched off.
                { if (proEnabled) navController.navigate(Routes.PRO) },
            )
        }
        if (proEnabled) {
            composable(Routes.PRO) {
                ProScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}
