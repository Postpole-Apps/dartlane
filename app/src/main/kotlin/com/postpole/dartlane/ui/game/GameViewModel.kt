package com.postpole.dartlane.ui.game

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.postpole.dartlane.analytics.Analytics
import com.postpole.dartlane.analytics.AnalyticsEvents
import com.postpole.dartlane.analytics.AnalyticsParams
import com.postpole.dartlane.data.GameProgress
import com.postpole.dartlane.data.LevelRepository
import com.postpole.dartlane.engine.Board
import com.postpole.dartlane.engine.GameState
import com.postpole.dartlane.engine.LevelBand
import com.postpole.dartlane.engine.MAX_LEVEL
import com.postpole.dartlane.engine.Rules
import com.postpole.dartlane.engine.TapOutcome
import com.postpole.dartlane.review.ReviewPrompter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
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
) : ViewModel() {
    val level: Int = (savedStateHandle.get<Int>("level") ?: 1).coerceIn(1, MAX_LEVEL)

    /** Set by the screen from the system animation scale. */
    @Volatile var reducedMotion: Boolean = false

    private val _state = MutableStateFlow<GameUiState?>(null)

    /** Null until the board has loaded. */
    val state: StateFlow<GameUiState?> = _state.asStateFlow()

    private val _effects = MutableSharedFlow<GameEffect>(extraBufferCapacity = 64)
    val effects: SharedFlow<GameEffect> = _effects.asSharedFlow()

    private var game: GameState? = null
    private var hints = 0
    private var dirty = false
    private var cleared = false
    private var reviewRequested = false
    private var lastResult = TapResult.None
    private var saveJob: Job? = null

    private val band get() = LevelBand.of(level).code

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val loaded = progress.loadSavedGame(level)
        if (loaded != null) {
            game = loaded.state
            hints = loaded.hints
        } else {
            game = GameState.start(levels.board(level))
        }
        analytics.logEvent(
            AnalyticsEvents.LEVEL_START,
            mapOf(AnalyticsParams.LEVEL_BAND to band, AnalyticsParams.RESUMED to yesNo(loaded != null)),
        )
        publish()
    }

    fun onTap(dartId: Int) {
        val current = game ?: return
        if (cleared) return
        val (next, outcome) = Rules.tap(current, dartId)
        when (outcome) {
            TapOutcome.Ignored -> return
            is TapOutcome.Exit -> {
                game = next
                dirty = true
                lastResult = TapResult.Cleared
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

    fun onUndo() {
        val current = game ?: return
        if (current.isComplete) return
        val restored = current.exitOrder.lastOrNull() ?: return
        game = Rules.undo(current) ?: return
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
        dirty = true
        lastResult = TapResult.None
        analytics.logEvent(AnalyticsEvents.LEVEL_RESTART, mapOf(AnalyticsParams.LEVEL_BAND to band))
        scheduleSave()
        publish()
    }

    /** Saves right away; called from the screen's onStop and when it is left. */
    fun onStop() {
        saveJob?.cancel()
        viewModelScope.launch { saveNow() }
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
        withContext(NonCancellable) { progress.saveGame(level, current, hints) }
    }

    private fun finish(travel: Int) {
        saveJob?.cancel()
        viewModelScope.launch {
            if (!reducedMotion) delay(exitDurationMs(travel))
            val done = game ?: return@launch
            val replay = try {
                val before = progress.isCleared(level)
                progress.recordClear(level, done.taps, done.bumps, hints)
                before
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                analytics.recordNonFatal(e)
                false
            }
            analytics.logEvent(
                AnalyticsEvents.LEVEL_COMPLETE,
                mapOf(
                    AnalyticsParams.LEVEL_BAND to band,
                    AnalyticsParams.CLEAN to yesNo(done.bumps == 0),
                    AnalyticsParams.REPLAY to yesNo(replay),
                ),
            )
            cleared = true
            if (!replay && level >= REVIEW_FROM_LEVEL && review.recordPositiveAction()) reviewRequested = true
            publish()
            hooks.onLevelCleared(level)
        }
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
        )
    }

    private fun yesNo(value: Boolean) = if (value) AnalyticsParams.YES else AnalyticsParams.NO

    companion object {
        const val SAVE_DEBOUNCE_MS = 300L
        const val REVIEW_FROM_LEVEL = 15
        const val RESTART_CONFIRM_ABOVE_TAPS = 3
    }
}
