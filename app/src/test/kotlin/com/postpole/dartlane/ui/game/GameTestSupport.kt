package com.postpole.dartlane.ui.game

import android.app.Activity
import androidx.lifecycle.SavedStateHandle
import com.postpole.dartlane.analytics.Analytics
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.postpole.dartlane.data.DefaultHintConfig
import com.postpole.dartlane.data.FixedBoardSource
import com.postpole.dartlane.data.GameProgress
import com.postpole.dartlane.data.HintAllowance
import com.postpole.dartlane.data.HintConfig
import com.postpole.dartlane.data.LevelRepository
import com.postpole.dartlane.data.LoadedGame
import com.postpole.dartlane.data.MutableClock
import com.postpole.dartlane.data.SettingsRepository
import com.postpole.dartlane.engine.GameState
import com.postpole.dartlane.review.ReviewPrompter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.io.File
import java.nio.file.Files
import java.time.ZoneOffset
import java.util.concurrent.CopyOnWriteArrayList

data class LoggedEvent(val name: String, val params: Map<String, Any>)

class RecordingAnalytics : Analytics {
    val events = CopyOnWriteArrayList<LoggedEvent>()

    override fun logEvent(name: String, params: Map<String, Any>) {
        events.add(LoggedEvent(name, params))
    }

    override fun setUserProperty(name: String, value: String?) = Unit
    override fun logScreenView(screenName: String) = Unit
    override fun recordNonFatal(throwable: Throwable) = Unit
}

data class Clear(val level: Int, val taps: Int, val bumps: Int, val hints: Int)

class FakeProgress(private val alreadyCleared: Set<Int> = emptySet()) : GameProgress {
    val clears = CopyOnWriteArrayList<Clear>()
    val saves = CopyOnWriteArrayList<Pair<Int, GameState>>()
    private var stored: LoadedGame? = null
    private var storedLevel: Int? = null

    override suspend fun loadSavedGame(level: Int): LoadedGame? = stored.takeIf { storedLevel == level }

    override suspend fun saveGame(level: Int, state: GameState, hints: Int) {
        saves.add(level to state)
        stored = LoadedGame(state, hints)
        storedLevel = level
    }

    override suspend fun recordClear(level: Int, taps: Int, bumps: Int, hints: Int) {
        clears.add(Clear(level, taps, bumps, hints))
    }

    override suspend fun isCleared(level: Int): Boolean = level in alreadyCleared
}

class FakeReview(private val answer: Boolean = false) : ReviewPrompter {
    val calls = CopyOnWriteArrayList<Unit>()

    override suspend fun recordPositiveAction(): Boolean {
        calls.add(Unit)
        return answer
    }
}

class CountingHooks : LevelFlowHooks {
    val cleared = CopyOnWriteArrayList<Int>()

    override suspend fun onLevelCleared(level: Int) {
        cleared.add(level)
    }

    override suspend fun beforeLeavingCleared(activity: Activity, level: Int) = Unit
}

/** Real settings and allowance on throwaway DataStore files, driven by [clock]. */
class GameTestEnv(
    val clock: MutableClock = MutableClock(),
    val config: HintConfig = DefaultHintConfig(),
) {
    // Unconfined keeps DataStore work on the calling thread, so the test dispatcher sees it finish.
    private val scope = CoroutineScope(Dispatchers.Unconfined + SupervisorJob())
    private val dir: File = Files.createTempDirectory("game-test").toFile()
    val settings = SettingsRepository(PreferenceDataStoreFactory.create(scope = scope) { File(dir, "settings.preferences_pb") })
    val allowance = HintAllowance(
        PreferenceDataStoreFactory.create(scope = scope) { File(dir, "progress.preferences_pb") },
        clock,
        { ZoneOffset.UTC },
        config,
    )

    fun close() {
        scope.cancel()
        dir.deleteRecursively()
    }
}

fun newGameViewModel(
    level: Int,
    progress: GameProgress = FakeProgress(),
    analytics: Analytics = RecordingAnalytics(),
    review: ReviewPrompter = FakeReview(),
    hooks: LevelFlowHooks = CountingHooks(),
    env: GameTestEnv = GameTestEnv(),
) = GameViewModel(
    SavedStateHandle(mapOf("level" to level)),
    LevelRepository(FixedBoardSource(), Dispatchers.Unconfined),
    progress,
    hooks,
    analytics,
    review,
    env.settings,
    env.allowance,
)

/** CHAIN: tapping 1 bumps against 2; then 3, 2, 1, 4 clear the board. */
val CHAIN_SOLUTION = listOf(1, 3, 2, 1, 4)
