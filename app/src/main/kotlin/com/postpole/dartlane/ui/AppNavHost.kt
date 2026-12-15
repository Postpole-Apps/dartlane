package com.postpole.dartlane.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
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
import com.postpole.dartlane.ui.stats.StatsScreen

object Routes {
    const val LEVELS = "levels"
    const val EXPERT_LEVELS = "levels/expert"
    const val GAME = "game/{track}/{level}"
    const val SETTINGS = "settings"
    const val STATS = "stats"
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
    settingsScreen: @Composable (
        onBack: () -> Unit,
        onOpenPro: (String) -> Unit,
        onOpenStats: () -> Unit,
    ) -> Unit = { onBack, onOpenPro, onOpenStats ->
        SettingsScreen(onBack = onBack, onOpenPro = onOpenPro, onOpenStats = onOpenStats)
    },
    statsScreen: @Composable (onBack: () -> Unit) -> Unit = { onBack -> StatsScreen(onBack = onBack) },
    proEnabled: Boolean = ProCatalog.ENABLED,
    /** Billing-backed Pro ownership; null while it is not known yet (Expert is not re-locked then). */
    isPro: Boolean? = true,
    startRoute: String = Routes.LEVELS,
    expertLevelsScreen: @Composable (onBack: () -> Unit, onOpenLevel: (Int) -> Unit) -> Unit = { onBack, onLevel ->
        ExpertLevelsScreen(onBack = onBack, onOpenLevel = onLevel)
    },
    gameScreen: @Composable (
        level: Int,
        onBack: () -> Unit,
        onNext: (Int) -> Unit,
        onOpenPro: (String) -> Unit,
    ) -> Unit = { level, onBack, onNext, onOpenPro ->
        GameScreen(level = level, onBack = onBack, onNext = onNext, onOpenPro = onOpenPro)
    },
) {
    val navController = rememberNavController()
    // Expert needs Pro. When Pro is gone (refund, restore, reconcile) or the back stack is restored
    // onto an Expert route without Pro, leave Expert. Only navigation is reset; all Expert data stays.
    val currentEntry by navController.currentBackStackEntryAsState()
    val route = currentEntry?.destination?.route
    val onExpertRoute = route == Routes.EXPERT_LEVELS ||
        (route == Routes.GAME && Track.fromCode(currentEntry?.arguments?.getString("track")) == Track.EXPERT)
    val expertLocked = isPro == false
    LaunchedEffect(expertLocked, onExpertRoute) {
        if (expertLocked && onExpertRoute) {
            navController.navigate(Routes.LEVELS) {
                popUpTo(navController.graph.id) { inclusive = true }
            }
        }
    }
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
    NavHost(navController = navController, startDestination = startRoute) {
        composable(Routes.LEVELS) {
            levelsScreen(
                { navController.navigate(Routes.SETTINGS) },
                { level -> navController.navigate(Routes.game(Track.MAIN, level)) },
                { navController.navigate(Routes.EXPERT_LEVELS) },
                openPro,
            )
        }
        composable(Routes.EXPERT_LEVELS) {
            if (!expertLocked) {
                expertLevelsScreen(
                    { navController.popBackStack() },
                    { level -> navController.navigate(Routes.game(Track.EXPERT, level)) },
                )
            }
        }
        composable(
            Routes.GAME,
            arguments = listOf(
                navArgument("track") { type = NavType.StringType },
                navArgument("level") { type = NavType.IntType },
            ),
        ) { entry ->
            val track = Track.fromCode(entry.arguments?.getString("track"))
            if (track != Track.EXPERT || !expertLocked) {
                gameScreen(
                    entry.arguments?.getInt("level") ?: 1,
                    { navController.popBackStack() },
                    { next ->
                        navController.navigate(Routes.game(track, next)) {
                            popUpTo(Routes.GAME) { inclusive = true }
                        }
                    },
                    openPro,
                )
            }
        }
        composable(Routes.SETTINGS) {
            settingsScreen({ navController.popBackStack() }, openPro, { navController.navigate(Routes.STATS) })
        }
        composable(Routes.STATS) {
            statsScreen { navController.popBackStack() }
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
