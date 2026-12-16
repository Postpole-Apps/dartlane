package com.postpole.dartlane.ui.game

import android.app.Activity
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.postpole.dartlane.analytics.Analytics
import com.postpole.dartlane.analytics.AnalyticsEvents
import com.postpole.dartlane.analytics.AnalyticsParams
import com.postpole.dartlane.ads.NoProPromptSignals
import com.postpole.dartlane.ads.ProPromptSignals
import com.postpole.dartlane.ads.NoRewardedHints
import com.postpole.dartlane.engine.LevelCatalog
import com.postpole.dartlane.ads.RewardedHints
import com.postpole.dartlane.data.GameProgress
import com.postpole.dartlane.data.GameSettings
import com.postpole.dartlane.data.HintBudget
import com.postpole.dartlane.data.UNLIMITED_HINT_MAX_LEVEL
import com.postpole.dartlane.engine.HintPicker
import com.postpole.dartlane.data.LevelRepository
import com.postpole.dartlane.engine.Board
import com.postpole.dartlane.engine.GameState
import com.postpole.dartlane.engine.LevelBand
import com.postpole.dartlane.engine.MAX_LEVEL
import com.postpole.dartlane.engine.Rules
import com.postpole.dartlane.engine.TapOutcome
import com.postpole.dartlane.engine.Track
import com.postpole.dartlane.review.ReviewPrompter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** The result of the latest tap, read out by TalkBack. */
enum class TapResult { None, Cleared, Blocked }

data class GameUiState(
    val level: Int,
    val board: Board,
    val remaining: Set<Int>,
    val taps: Int,
    val bumps: Int,
    val canUndo: Boolean,
    val canRestart: Boolean,
    /** True once the last exit animation has finished and the clear is recorded. */
    val cleared: Boolean,
    val hasNext: Boolean,
    val lastResult: TapResult,
    /** The review sheet should be launched now (the cleared card is showing). */
    val reviewRequested: Boolean,
    /** The dart a shown hint points at, until the next tap, Undo or Restart. */
    val hintDartId: Int? = null,
    /** Bumped on every hint tap, so a repeated hint is announced and pulsed again. */
    val hintTick: Int = 0,
    /** Free hints left today; null on levels with unlimited hints. */
    val hintsLeft: Int? = null,
    /** The "no hints left" sheet is open. */
    val hintsOutOpen: Boolean = false,
    /** The intro tip (levels 1 and 2, first time only) is showing above the board. */
    val showTip: Boolean = false,
)

/** Cosmetic events for the board; the state has already changed when one is emitted. */
sealed interface GameEffect {
    data class Exit(val dartId: Int, val travel: Int) : GameEffect
    data class Bump(val dartId: Int, val blockerId: Int, val gap: Int) : GameEffect
    data class Restore(val dartId: Int) : GameEffect
}

@HiltViewModel
class GameViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val levels: LevelRepository,
    private val progress: GameProgress,
    val hooks: LevelFlowHooks,
    private val analytics: Analytics,
    private val review: ReviewPrompter,
    private val hintBudget: HintBudget,
    private val settings: GameSettings,
    private val rewarded: RewardedHints = NoRewardedHints,
    private val prompts: ProPromptSignals = NoProPromptSignals,
) : ViewModel() {
    val level: Int = (savedStateHandle.get<Int>("level") ?: 1).coerceIn(1, MAX_LEVEL)

    /** The track this level belongs to; a missing argument means the main track. */
    val track: Track = Track.fromCode(savedStateHandle.get<String>("track"))

    /** Set by the screen from the system animation scale. */
    @Volatile var reducedMotion: Boolean = false

    private val _state = MutableStateFlow<GameUiState?>(null)

    /** Null until the board has loaded. */
    val state: StateFlow<GameUiState?> = _state.asStateFlow()

    private val _loadFailed = MutableStateFlow(false)

    /** True when the board could not be built; the screen shows an error with a way back. */
    val loadFailed: StateFlow<Boolean> = _loadFailed.asStateFlow()

    private val _effects = MutableSharedFlow<GameEffect>(extraBufferCapacity = 64)
    val effects: SharedFlow<GameEffect> = _effects.asSharedFlow()

    private var game: GameState? = null
    private var hintDartId: Int? = null
    private var hintTick = 0
    private var hintBusy = false
    private var hintsLeft: Int? = null
    private var hintsOutOpen = false
    private var showTip = false
    private var dirty = false
    private var cleared = false
    private var reviewRequested = false
    private var lastResult = TapResult.None
    private var saveJob: Job? = null

    private val band get() = LevelBand.of(level).code

    /** Only the first main levels have unlimited hints; every Expert board uses the daily hints. */
    private val hasUnlimitedHints get() = track == Track.MAIN && level <= UNLIMITED_HINT_MAX_LEVEL

    /** Analytics params; the Expert track adds `track=expert` (main events stay as they were). */
    private fun params(vararg pairs: Pair<String, Any>): Map<String, Any> = buildMap {
        putAll(pairs)
        if (track == Track.EXPERT) put(AnalyticsParams.TRACK, track.code)
    }

    /** True when the "Watch an ad for 1 hint" offer may be shown in the no-hints sheet. */
    val rewardedAvailable: StateFlow<Boolean> =
        rewarded.available.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Set while a rewarded hint is being used, so `hint_used` says where the hint came from. */
    private var rewardedHint = false

    /** Whether taps vibrate; read by the screen. */
    val hapticsEnabled: StateFlow<Boolean> =
        settings.hapticsEnabled.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    /** Whether exits and bumps play a sound; read by the screen. */
    val soundEnabled: StateFlow<Boolean> =
        settings.soundEnabled.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    init {
        viewModelScope.launch { load() }
        if (!hasUnlimitedHints) {
            viewModelScope.launch {
                hintBudget.remainingToday.collect {
                    hintsLeft = it
                    publish()
                }
            }
        }
    }

    private suspend fun load() {
        val loaded = try {
            progress.loadSavedGame(level, track)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            analytics.recordNonFatal(e)
            null
        }
        if (loaded != null) {
            game = loaded.state.copy(hints = loaded.hints)
        } else {
            game = try {
                GameState.start(levels.board(level, track))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                analytics.recordNonFatal(e)
                _loadFailed.value = true
                return
            }
        }
        analytics.logEvent(
            AnalyticsEvents.LEVEL_START,
            params(AnalyticsParams.LEVEL_BAND to band, AnalyticsParams.RESUMED to yesNo(loaded != null)),
        )
        showTip = try {
            track == Track.MAIN && level in 1..2 && !settings.tipSeen(level).first()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            analytics.recordNonFatal(e)
            false
        }
        publish()
    }

    fun onTap(dartId: Int) {
        val current = game ?: return
        if (cleared) return
        val (next, outcome) = Rules.tap(current, dartId)
        if (outcome == TapOutcome.Ignored) return
        hintDartId = null
        when (outcome) {
            TapOutcome.Ignored -> return
            is TapOutcome.Exit -> {
                game = next
                dirty = true
                lastResult = TapResult.Cleared
                dismissTip()
                _effects.tryEmit(GameEffect.Exit(outcome.dartId, outcome.travel))
                if (next.isComplete) finish(outcome.travel) else scheduleSave()
            }
            is TapOutcome.Bump -> {
                game = next
                dirty = true
                lastResult = TapResult.Blocked
                _effects.tryEmit(GameEffect.Bump(outcome.dartId, outcome.blockerId, outcome.gap))
            }
        }
        publish()
    }

    /** Shows a hint, or opens the "no hints left" sheet when today's free hints are used up. */
    fun onHint() {
        val current = game ?: return
        if (cleared || current.isComplete) return
        if (hintDartId != null || hintBusy) {
            // The hint is on screen or on its way: say it again, and don't use another one.
            hintTick++
            publish()
            return
        }
        hintBusy = true
        viewModelScope.launch {
            try {
                runHint()
            } finally {
                hintBusy = false
            }
        }
    }

    private suspend fun runHint() {
        run {
            val unlimited = hasUnlimitedHints
            if (!unlimited && !hintBudget.consume()) {
                hintsOutOpen = true
                analytics.logEvent(AnalyticsEvents.HINTS_OUT, params(AnalyticsParams.LEVEL_BAND to band))
                publish()
                return
            }
            val latest = game ?: return
            val id = HintPicker.pick(latest) ?: return
            game = Rules.withHint(latest)
            dirty = true
            hintDartId = id
            hintTick++
            analytics.logEvent(
                AnalyticsEvents.HINT_USED,
                params(
                    AnalyticsParams.LEVEL_BAND to band,
                    AnalyticsParams.SOURCE to when {
                        rewardedHint -> AnalyticsParams.SOURCE_REWARDED
                        unlimited -> AnalyticsParams.SOURCE_INTRO
                        else -> AnalyticsParams.SOURCE_FREE
                    },
                ),
            )
            scheduleSave()
            publish()
        }
    }

    /**
     * "Watch an ad for 1 hint". Only an earned reward grants anything: exactly one hint, which is
     * then shown. Closing the ad early leaves the sheet as it was.
     */
    fun onWatchRewardedHint(activity: Activity) {
        if (hintBusy) return
        hintBusy = true
        viewModelScope.launch {
            try {
                if (!rewarded.show(activity)) return@launch
                hintBudget.grantOne()
                hintsOutOpen = false
                rewardedHint = true
                try {
                    runHint()
                } finally {
                    rewardedHint = false
                }
            } finally {
                hintBusy = false
            }
        }
    }

    fun onHintsOutDismissed() {
        hintsOutOpen = false
        publish()
    }

    private fun dismissTip() {
        if (!showTip) return
        showTip = false
        viewModelScope.launch { settings.markTipSeen(level) }
    }

    fun onUndo() {
        val current = game ?: return
        if (current.isComplete) return
        val restored = current.exitOrder.lastOrNull() ?: return
        game = Rules.undo(current) ?: return
        hintDartId = null
        dirty = true
        lastResult = TapResult.None
        _effects.tryEmit(GameEffect.Restore(restored))
        scheduleSave()
        publish()
    }

    /** Puts every dart back. The screen asks for confirmation first when more than 3 taps were made. */
    fun onRestart() {
        val current = game ?: return
        if (current.isComplete || current.taps == 0) return
        game = Rules.restart(current)
        hintDartId = null
        dirty = true
        lastResult = TapResult.None
        analytics.logEvent(AnalyticsEvents.LEVEL_RESTART, params(AnalyticsParams.LEVEL_BAND to band))
        scheduleSave()
        publish()
    }

    /**
     * Starts the level over from the cleared card. Nothing is stored until the next clear, and
     * recordClear's merge keeps the better run, so a worse replay never replaces the old result.
     */
    fun onReplay() {
        val current = game ?: return
        if (!cleared) return
        game = Rules.restart(current)
        cleared = false
        reviewRequested = false
        hintDartId = null
        dirty = false
        lastResult = TapResult.None
        analytics.logEvent(AnalyticsEvents.LEVEL_RESTART, params(AnalyticsParams.LEVEL_BAND to band))
        publish()
    }

    /** Saves right away; called from the screen's onStop and when it is left. */
    fun onStop() {
        saveJob?.cancel()
        viewModelScope.launch { saveNow() }
    }

    /** The Play review sheet failed to open: recorded, never shown to the player. */
    fun onReviewError(e: Throwable) {
        runCatching { analytics.recordNonFatal(e) }
    }

    fun onReviewHandled() {
        reviewRequested = false
        publish()
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(SAVE_DEBOUNCE_MS)
            saveNow()
        }
    }

    private suspend fun saveNow() {
        val current = game ?: return
        // A finished level has its save cleared by recordClear; saving now would bring it back.
        if (!dirty || current.isComplete) return
        dirty = false
        try {
            withContext(NonCancellable) { progress.saveGame(level, current, current.hints, track) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Keep the change so the next save retries it.
            dirty = true
            analytics.recordNonFatal(e)
        }
    }

    private fun finish(travel: Int) {
        saveJob?.cancel()
        viewModelScope.launch {
            if (!reducedMotion) delay(exitDurationMs(travel))
            val done = game ?: return@launch
            val replay = try {
                val before = progress.isCleared(level, track)
                progress.recordClear(level, done.taps, done.bumps, done.hints, track)
                before
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                analytics.recordNonFatal(e)
                false
            }
            analytics.logEvent(
                AnalyticsEvents.LEVEL_COMPLETE,
                params(
                    AnalyticsParams.LEVEL_BAND to band,
                    AnalyticsParams.CLEAN to yesNo(done.bumps == 0),
                    AnalyticsParams.REPLAY to yesNo(replay),
                ),
            )
            cleared = true
            if (!replay && level >= REVIEW_FROM_LEVEL && review.recordPositiveAction()) reviewRequested = true
            publish()
            if (!replay) reportFirstClear()
            hooks.onLevelCleared(level, firstClear = !replay)
        }
    }

    /** Tells the Pro prompts about a first clear and a finished chapter. They only record; nothing shows here. */
    private suspend fun reportFirstClear() {
        try {
            val main = progress.clearedLevels(Track.MAIN)
            val total = main.size + progress.clearedLevels(Track.EXPERT).size
            prompts.onFirstClear(total)
            if (track == Track.MAIN) {
                val chapter = LevelCatalog.chapterOf(level)
                if (LevelCatalog.levelsIn(chapter).all { it in main }) prompts.onChapterComplete(chapter)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            analytics.recordNonFatal(e)
        }
    }

    override fun onCleared() {
        prompts.onGameLeft()
    }

    private fun publish() {
        val g = game ?: return
        _state.value = GameUiState(
            level = level,
            board = g.board,
            remaining = g.remaining,
            taps = g.taps,
            bumps = g.bumps,
            canUndo = g.exitOrder.isNotEmpty() && !g.isComplete,
            canRestart = g.taps > 0 && !g.isComplete,
            cleared = cleared,
            hasNext = level < MAX_LEVEL,
            lastResult = lastResult,
            reviewRequested = reviewRequested,
            hintDartId = hintDartId,
            hintTick = hintTick,
            hintsLeft = if (hasUnlimitedHints) null else hintsLeft,
            hintsOutOpen = hintsOutOpen,
            showTip = showTip,
        )
    }

    private fun yesNo(value: Boolean) = if (value) AnalyticsParams.YES else AnalyticsParams.NO

    companion object {
        const val SAVE_DEBOUNCE_MS = 300L
        const val REVIEW_FROM_LEVEL = 15
        const val RESTART_CONFIRM_ABOVE_TAPS = 3
    }
}
