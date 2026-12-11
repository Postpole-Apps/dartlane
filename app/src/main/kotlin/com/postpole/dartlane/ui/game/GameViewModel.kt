package com.postpole.dartlane.ui.game

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.postpole.dartlane.analytics.Analytics
import com.postpole.dartlane.analytics.AnalyticsEvents
import com.postpole.dartlane.analytics.AnalyticsParams
import com.postpole.dartlane.data.GameProgress
import com.postpole.dartlane.data.HintAllowance
import com.postpole.dartlane.data.LevelRepository
import com.postpole.dartlane.data.SettingsRepository
import com.postpole.dartlane.engine.Board
import com.postpole.dartlane.engine.GameState
import com.postpole.dartlane.engine.HintPicker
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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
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
    /** Free hints left today; null on levels 1-3, where hints are unlimited and the badge is hidden. */
    val hintsLeft: Int? = null,
    /** The dart a hint points at, until the next tap, Undo or Restart. */
    val hintDartId: Int? = null,
    /** Bumps on every hint request so a repeated hint is announced and pulsed again. */
    val hintNonce: Int = 0,
    /** 1 or 2 while that level's intro tip is showing, else null. */
    val tipLevel: Int? = null,
    val hintsOutVisible: Boolean = false,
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
    private val settings: SettingsRepository,
    private val allowance: HintAllowance,
) : ViewModel() {
    val level: Int = (savedStateHandle.get<Int>("level") ?: 1).coerceIn(1, MAX_LEVEL)

    /** Set by the screen from the system animation scale. */
    @Volatile var reducedMotion: Boolean = false

    private val _state = MutableStateFlow<GameUiState?>(null)

    /** Null until the board has loaded. */
    val state: StateFlow<GameUiState?> = _state.asStateFlow()

    private val _effects = MutableSharedFlow<GameEffect>(extraBufferCapacity = 64)
    val effects: SharedFlow<GameEffect> = _effects.asSharedFlow()

    /** Whether taps vibrate. The screen passes it to the haptic seam. */
    val hapticsEnabled: StateFlow<Boolean> =
        settings.hapticsEnabled.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    private var game: GameState? = null
    private var dirty = false
    private var cleared = false
    private var reviewRequested = false
    private var lastResult = TapResult.None
    private var saveJob: Job? = null
    private var hintDartId: Int? = null
    private var hintNonce = 0
    private var hintsLeft: Int? = null
    private var hintsOutVisible = false
    private var hintBusy = false
    private var tipLevel: Int? = null

    private val band get() = LevelBand.of(level).code

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val loaded = progress.loadSavedGame(level)
        game = loaded?.state?.copy(hints = loaded.hints) ?: GameState.start(levels.board(level))
        if (level <= LAST_TIP_LEVEL && !settings.isTipSeen(level)) tipLevel = level
        refreshAllowance()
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
                hintDartId = null
                dismissTip()
                dirty = true
                lastResult = TapResult.Cleared
                _effects.tryEmit(GameEffect.Exit(outcome.dartId, outcome.travel))
                if (next.isComplete) finish(outcome.travel) else scheduleSave()
            }
            is TapOutcome.Bump -> {
                game = next
                hintDartId = null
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
        analytics.logEvent(AnalyticsEvents.LEVEL_RESTART, mapOf(AnalyticsParams.LEVEL_BAND to band))
        scheduleSave()
        publish()
    }

    /**
     * Points at a safe dart. Free hints are used up first; at 0 the "no hints" sheet opens instead.
     * Asking again while a hint is showing only repeats it and uses nothing.
     */
    fun onHint() {
        val current = game ?: return
        if (cleared || current.isComplete || hintBusy) return
        if (hintDartId != null) {
            hintNonce++
            publish()
            return
        }
        hintBusy = true
        viewModelScope.launch {
            try {
                val unlimited = HintAllowance.isUnlimited(level)
                if (!unlimited && !allowance.consume()) {
                    hintsLeft = 0
                    hintsOutVisible = true
                    analytics.logEvent(AnalyticsEvents.HINTS_OUT, mapOf(AnalyticsParams.LEVEL_BAND to band))
                } else {
                    val latest = game ?: return@launch
                    val id = HintPicker.pick(latest) ?: return@launch
                    game = Rules.withHint(latest)
                    dirty = true
                    hintDartId = id
                    hintNonce++
                    analytics.logEvent(
                        AnalyticsEvents.HINT_USED,
                        mapOf(
                            AnalyticsParams.LEVEL_BAND to band,
                            AnalyticsParams.SOURCE to
                                if (unlimited) AnalyticsParams.SOURCE_INTRO else AnalyticsParams.SOURCE_FREE,
                        ),
                    )
                    refreshAllowance()
                    scheduleSave()
                }
                publish()
            } finally {
                hintBusy = false
            }
        }
    }

    fun onHintsOutDismissed() {
        hintsOutVisible = false
        publish()
    }

    /** Re-reads the daily allowance, so a midnight that passed while the app was open is picked up. */
    fun onResume() {
        viewModelScope.launch {
            refreshAllowance()
            publish()
        }
    }

    private suspend fun refreshAllowance() {
        hintsLeft = if (HintAllowance.isUnlimited(level)) null else allowance.remainingNow()
    }

    /** The first exit hides the intro tip for good. */
    private fun dismissTip() {
        val shown = tipLevel ?: return
        tipLevel = null
        viewModelScope.launch { settings.setTipSeen(shown) }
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
        withContext(NonCancellable) { progress.saveGame(level, current, current.hints) }
    }

    private fun finish(travel: Int) {
        saveJob?.cancel()
        viewModelScope.launch {
            if (!reducedMotion) delay(exitDurationMs(travel))
            val done = game ?: return@launch
            val replay = try {
                val before = progress.isCleared(level)
                progress.recordClear(level, done.taps, done.bumps, done.hints)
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
            hintsLeft = hintsLeft,
            hintDartId = hintDartId,
            hintNonce = hintNonce,
            tipLevel = tipLevel,
            hintsOutVisible = hintsOutVisible,
        )
    }

    private fun yesNo(value: Boolean) = if (value) AnalyticsParams.YES else AnalyticsParams.NO

    companion object {
        const val SAVE_DEBOUNCE_MS = 300L
        const val REVIEW_FROM_LEVEL = 15
        const val RESTART_CONFIRM_ABOVE_TAPS = 3
        const val LAST_TIP_LEVEL = 2
    }
}
