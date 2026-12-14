package com.postpole.dartlane.ui.levels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.postpole.dartlane.ads.AdsController
import com.postpole.dartlane.analytics.Analytics
import com.postpole.dartlane.analytics.AnalyticsEvents
import com.postpole.dartlane.analytics.AnalyticsParams
import com.postpole.dartlane.billing.BillingRepository
import com.postpole.dartlane.data.LevelResult
import com.postpole.dartlane.data.ProgressRepository
import com.postpole.dartlane.engine.LevelBand
import com.postpole.dartlane.engine.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * What the Levels screen shows. [currentLevel] is the highest playable level and [cleared] the
 * set of cleared levels. [savedGameLevel] is the level of the in-progress save, if any.
 */
data class LevelsUiState(
    val currentLevel: Int,
    val cleared: Set<Int>,
    val savedGameLevel: Int?,
    /** Cleared levels whose best result has no bumps. */
    val clean: Set<Int> = emptySet(),
)

/** Maps stored results to the Levels screen state; a level is clean when its best result has 0 bumps. */
fun levelsUiState(current: Int, results: List<LevelResult>, saved: Int?): LevelsUiState =
    LevelsUiState(
        currentLevel = current,
        cleared = results.mapTo(HashSet()) { it.level },
        savedGameLevel = saved,
        clean = results.filter { it.bestBumps == 0 }.mapTo(HashSet()) { it.level },
    )

@HiltViewModel
class LevelsViewModel @Inject constructor(
    private val progress: ProgressRepository,
    private val analytics: Analytics,
    ads: AdsController,
    billing: BillingRepository,
) : ViewModel() {
    /** Whether the Levels banner may show; false at once when Remove ads is owned. */
    val bannerAllowed: StateFlow<Boolean> = ads.bannerAllowed

    /** True for a Pro owner: the Expert card opens the track instead of the Pro screen. */
    val isPro: StateFlow<Boolean> = billing.isPro

    /** Null until the first values arrive from storage. */
    val state: StateFlow<LevelsUiState?> = stateFor(Track.MAIN)

    /** The Expert track's state, the same shape as [state]. */
    val expertState: StateFlow<LevelsUiState?> = stateFor(Track.EXPERT)

    private fun stateFor(track: Track): StateFlow<LevelsUiState?> = combine(
        progress.currentLevelFor(track),
        progress.resultsFor(track),
        progress.savedGameLevelFor(track),
    ) { current, results, saved ->
        levelsUiState(current, results, saved)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Logs only the level band (and `track=expert` for Expert), never the level number. */
    fun onLevelSelected(level: Int, track: Track = Track.MAIN) {
        analytics.logEvent(
            AnalyticsEvents.LEVEL_SELECTED,
            buildMap {
                put(AnalyticsParams.LEVEL_BAND, LevelBand.of(level).code)
                if (track == Track.EXPERT) put(AnalyticsParams.TRACK, track.code)
            },
        )
    }
}
