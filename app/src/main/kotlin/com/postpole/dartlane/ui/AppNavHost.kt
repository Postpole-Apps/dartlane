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
import com.postpole.dartlane.engine.Track
import com.postpole.dartlane.ui.game.GameScreen
import com.postpole.dartlane.ui.levels.ExpertLevelsScreen
import com.postpole.dartlane.ui.levels.LevelsScreen
import com.postpole.dartlane.ui.pro.ProScreen
import com.postpole.dartlane.ui.pro.ProTrigger
import com.postpole.dartlane.ui.settings.SettingsScreen

object Routes {
    const val LEVELS = "levels"
    const val EXPERT_LEVELS = "levels/expert"
    const val GAME = "game/{track}/{level}"
    const val SETTINGS = "settings"
    const val PRO = "pro?trigger={trigger}"

    fun game(track: Track, level: Int) = "game/${track.code}/$level"

    fun pro(trigger: String) = "pro?trigger=$trigger"
}

@Composable
fun AppNavHost(
    onScreen: (String) -> Unit = {},
    levelsScreen: @Composable (
        onOpenSettings: () -> Unit,
        onOpenLevel: (Int) -> Unit,
        onOpenExpert: () -> Unit,
        onOpenPro: (String) -> Unit,
    ) -> Unit = { onSettings, onLevel, onExpert, onPro ->
        LevelsScreen(onOpenSettings = onSettings, onOpenLevel = onLevel, onOpenExpert = onExpert, onOpenPro = onPro)
    },
    settingsScreen: @Composable (onBack: () -> Unit, onOpenPro: (String) -> Unit) -> Unit = { onBack, onOpenPro ->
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
    // The only entry points to Pro; no-ops while the Pro offer is switched off.
    val openPro: (String) -> Unit = { trigger ->
        if (proEnabled) navController.navigate(Routes.pro(ProTrigger.sanitize(trigger)))
    }
    NavHost(navController = navController, startDestination = Routes.LEVELS) {
        composable(Routes.LEVELS) {
            levelsScreen(
                { navController.navigate(Routes.SETTINGS) },
                { level -> navController.navigate(Routes.game(Track.MAIN, level)) },
                { navController.navigate(Routes.EXPERT_LEVELS) },
                openPro,
            )
        }
        composable(Routes.EXPERT_LEVELS) {
            ExpertLevelsScreen(
                onBack = { navController.popBackStack() },
                onOpenLevel = { level -> navController.navigate(Routes.game(Track.EXPERT, level)) },
            )
        }
        composable(
            Routes.GAME,
            arguments = listOf(
                navArgument("track") { type = NavType.StringType },
                navArgument("level") { type = NavType.IntType },
            ),
        ) { entry ->
            val track = Track.fromCode(entry.arguments?.getString("track"))
            GameScreen(
                level = entry.arguments?.getInt("level") ?: 1,
                onBack = { navController.popBackStack() },
                onNext = { next ->
                    navController.navigate(Routes.game(track, next)) {
                        popUpTo(Routes.GAME) { inclusive = true }
                    }
                },
            )
        }
        composable(Routes.SETTINGS) {
            settingsScreen({ navController.popBackStack() }, openPro)
        }
        if (proEnabled) {
            composable(
                Routes.PRO,
                arguments = listOf(
                    navArgument(ProTrigger.ARG) {
                        type = NavType.StringType
                        defaultValue = ProTrigger.SETTINGS
                    },
                ),
            ) {
                ProScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}
