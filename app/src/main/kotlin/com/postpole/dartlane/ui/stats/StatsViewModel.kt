package com.postpole.dartlane.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.postpole.dartlane.analytics.Analytics
import com.postpole.dartlane.data.LevelResult
import com.postpole.dartlane.engine.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** What the stats screen reads: stored results per track and whether Pro is active. */
interface StatsSource {
    fun resultsFor(track: Track): Flow<List<LevelResult>>

    val isPro: Flow<Boolean>
}

/** The numbers for one track, computed from its stored best results. */
data class TrackStats(
    val cleared: Int,
    /** Cleared levels whose best run has no bumps. */
    val clean: Int,
    /** Bumps summed over the best runs. */
    val totalBumps: Int,
    /** When level 1 was first cleared (epoch millis), if it was. */
    val firstClearAt: Long?,
)

fun statsFor(results: List<LevelResult>): TrackStats = TrackStats(
    cleared = results.size,
    clean = results.count { it.bestBumps == 0 },
    totalBumps = results.sumOf { it.bestBumps },
    firstClearAt = results.firstOrNull { it.level == 1 }?.firstClearedAt,
)

sealed interface StatsUiState {
    data object Loading : StatsUiState

    data object Empty : StatsUiState

    /** [expert] is null unless Pro is active and the Expert track has results. */
    data class Content(val main: TrackStats?, val expert: TrackStats?) : StatsUiState
}

fun statsState(main: List<LevelResult>, expert: List<LevelResult>, isPro: Boolean): StatsUiState {
    val mainStats = if (main.isEmpty()) null else statsFor(main)
    val expertStats = if (isPro && expert.isNotEmpty()) statsFor(expert) else null
    return if (mainStats == null && expertStats == null) StatsUiState.Empty else StatsUiState.Content(mainStats, expertStats)
}

@HiltViewModel
class StatsViewModel @Inject constructor(
    source: StatsSource,
    private val analytics: Analytics,
) : ViewModel() {
    val state: StateFlow<StatsUiState> = combine(
        source.resultsFor(Track.MAIN),
        source.resultsFor(Track.EXPERT),
        source.isPro,
    ) { main, expert, pro -> statsState(main, expert, pro) }
        .catch { e ->
            if (e is CancellationException) throw e
            analytics.recordNonFatal(e)
            emit(StatsUiState.Empty)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsUiState.Loading)
}
