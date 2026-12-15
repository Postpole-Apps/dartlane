package com.postpole.dartlane.ui.game

import android.app.Activity
import androidx.lifecycle.SavedStateHandle
import com.postpole.dartlane.analytics.Analytics
import com.postpole.dartlane.data.FixedBoardSource
import com.postpole.dartlane.data.GameProgress
import com.postpole.dartlane.data.GameSettings
import com.postpole.dartlane.data.HintBudget
import com.postpole.dartlane.data.LevelRepository
import com.postpole.dartlane.data.LevelSource
import com.postpole.dartlane.data.LoadedGame
import com.postpole.dartlane.engine.Board
import com.postpole.dartlane.engine.GameState
import com.postpole.dartlane.engine.Track
import com.postpole.dartlane.review.ReviewPrompter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

data class LoggedEvent(val name: String, val params: Map<String, Any>)

class RecordingAnalytics : Analytics {
    val events = CopyOnWriteArrayList<LoggedEvent>()

    override fun logEvent(name: String, params: Map<String, Any>) {
        events.add(LoggedEvent(name, params))
    }

    override fun setUserProperty(name: String, value: String?) = Unit
    override fun logScreenView(screenName: String) = Unit
    val nonFatals = CopyOnWriteArrayList<Throwable>()

    override fun recordNonFatal(throwable: Throwable) {
        nonFatals.add(throwable)
    }
}

/** A [GameProgress] whose load and/or save throw while the matching flag is set. */
class ThrowingProgress(
    @Volatile var failLoad: Boolean = false,
    @Volatile var failSave: Boolean = false,
    private val error: Throwable = java.io.IOException("disk"),
) : GameProgress {
    val inner = FakeProgress()

    override suspend fun loadSavedGame(level: Int, track: Track): LoadedGame? {
        if (failLoad) throw error
        return inner.loadSavedGame(level, track)
    }

    override suspend fun saveGame(level: Int, state: GameState, hints: Int, track: Track) {
        if (failSave) throw error
        inner.saveGame(level, state, hints, track)
    }

    override suspend fun recordClear(level: Int, taps: Int, bumps: Int, hints: Int, track: Track) =
        inner.recordClear(level, taps, bumps, hints, track)

    override suspend fun isCleared(level: Int, track: Track): Boolean = inner.isCleared(level, track)
}

class ThrowingLevelSource(private val error: Throwable = IllegalStateException("bad board")) : LevelSource {
    override fun load(n: Int, track: Track): Board = throw error
}

data class Clear(val level: Int, val taps: Int, val bumps: Int, val hints: Int, val track: Track = Track.MAIN)

class FakeProgress(
    private val alreadyCleared: Set<Int> = emptySet(),
    private val alreadyClearedExpert: Set<Int> = emptySet(),
) : GameProgress {
    val clears = CopyOnWriteArrayList<Clear>()
    val saves = CopyOnWriteArrayList<Pair<Int, GameState>>()
    private val stored = java.util.concurrent.ConcurrentHashMap<Track, Pair<Int, LoadedGame>>()

    override suspend fun loadSavedGame(level: Int, track: Track): LoadedGame? =
        stored[track]?.takeIf { it.first == level }?.second

    override suspend fun saveGame(level: Int, state: GameState, hints: Int, track: Track) {
        saves.add(level to state)
        stored[track] = level to LoadedGame(state, hints)
    }

    override suspend fun recordClear(level: Int, taps: Int, bumps: Int, hints: Int, track: Track) {
        clears.add(Clear(level, taps, bumps, hints, track))
    }

    override suspend fun isCleared(level: Int, track: Track): Boolean =
        level in if (track == Track.EXPERT) alreadyClearedExpert else alreadyCleared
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

    val firstClears = CopyOnWriteArrayList<Boolean>()

    override suspend fun onLevelCleared(level: Int, firstClear: Boolean) {
        cleared.add(level)
        firstClears.add(firstClear)
    }

    override suspend fun beforeLeavingCleared(activity: Activity, level: Int) = Unit
}

class FakeHintBudget(initial: Int = 3, private val consumeDelayMs: Long = 0) : HintBudget {
    private val left = MutableStateFlow(initial)
    val consumed = AtomicInteger(0)

    override val remainingToday: Flow<Int> = left

    override suspend fun consume(): Boolean {
        if (consumeDelayMs > 0) kotlinx.coroutines.delay(consumeDelayMs)
        if (left.value <= 0) return false
        left.value -= 1
        consumed.incrementAndGet()
        return true
    }

    val granted = AtomicInteger(0)

    override suspend fun grantOne() {
        left.value += 1
        granted.incrementAndGet()
    }
}

class FakeGameSettings(haptics: Boolean = true) : GameSettings {
    val haptics = MutableStateFlow(haptics)
    private val seen = MutableStateFlow(emptySet<Int>())

    val sound = MutableStateFlow(true)

    override val hapticsEnabled: Flow<Boolean> = this.haptics
    override val soundEnabled: Flow<Boolean> = sound

    override fun tipSeen(level: Int): Flow<Boolean> = seen.map { level in it || level !in 1..2 }

    override suspend fun markTipSeen(level: Int) {
        seen.value = seen.value + level
    }
}

fun newGameViewModel(
    level: Int,
    progress: GameProgress = FakeProgress(),
    analytics: Analytics = RecordingAnalytics(),
    review: ReviewPrompter = FakeReview(),
    hooks: LevelFlowHooks = CountingHooks(),
    hintBudget: HintBudget = FakeHintBudget(),
    settings: GameSettings = FakeGameSettings(),
    source: LevelSource = FixedBoardSource(),
    rewarded: com.postpole.dartlane.ads.RewardedHints = com.postpole.dartlane.ads.NoRewardedHints,
    track: Track = Track.MAIN,
    prompts: com.postpole.dartlane.ads.ProPromptSignals = com.postpole.dartlane.ads.NoProPromptSignals,
) = GameViewModel(
    SavedStateHandle(mapOf("level" to level, "track" to track.code)),
    LevelRepository(source, Dispatchers.Unconfined),
    progress,
    hooks,
    analytics,
    review,
    hintBudget,
    settings,
    rewarded,
    prompts,
)

/** CHAIN: tapping 1 bumps against 2; then 3, 2, 1, 4 clear the board. */
val CHAIN_SOLUTION = listOf(1, 3, 2, 1, 4)
