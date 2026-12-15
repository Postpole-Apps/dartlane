package com.postpole.dartlane.ui.stats

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.postpole.dartlane.R
import com.postpole.dartlane.ads.RecordingAnalytics
import com.postpole.dartlane.data.LevelResult
import com.postpole.dartlane.engine.Track
import com.postpole.dartlane.ui.theme.DartlaneTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private fun result(level: Int, bumps: Int, taps: Int = 5, at: Long = 1_000L * level) =
    LevelResult(level, at, taps, bumps, 0)

private class FakeSource(
    private val main: Flow<List<LevelResult>> = flowOf(emptyList()),
    private val expert: Flow<List<LevelResult>> = flowOf(emptyList()),
    override val isPro: Flow<Boolean> = flowOf(false),
) : StatsSource {
    override fun resultsFor(track: Track) = if (track == Track.EXPERT) expert else main
}

class StatsForTest {
    @Test fun none() {
        assertEquals(TrackStats(0, 0, 0, null), statsFor(emptyList()))
    }

    @Test fun oneCleanResult() {
        assertEquals(TrackStats(1, 1, 0, 1_000L), statsFor(listOf(result(1, 0))))
    }

    @Test fun oneBumpedResultIsNotClean() {
        assertEquals(TrackStats(1, 0, 3, null), statsFor(listOf(result(2, 3))))
    }

    @Test fun manyMixed() {
        val stats = statsFor(listOf(result(1, 0), result(2, 2), result(3, 0), result(4, 5)))
        assertEquals(TrackStats(4, 2, 7, 1_000L), stats)
    }

    @Test fun expertShownOnlyWithProAndResults() {
        val main = listOf(result(1, 0))
        val expert = listOf(result(1, 1))
        assertNull((statsState(main, expert, false) as StatsUiState.Content).expert)
        assertNull((statsState(main, emptyList(), true) as StatsUiState.Content).expert)
        assertEquals(TrackStats(1, 0, 1, 1_000L), (statsState(main, expert, true) as StatsUiState.Content).expert)
    }

    @Test fun noResultsIsEmpty() {
        assertEquals(StatsUiState.Empty, statsState(emptyList(), emptyList(), true))
        assertEquals(StatsUiState.Empty, statsState(emptyList(), listOf(result(1, 0)), false))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun populated() = runTest {
        val vm = StatsViewModel(FakeSource(main = flowOf(listOf(result(1, 0), result(2, 1)))), RecordingAnalytics())
        assertEquals(
            StatsUiState.Content(TrackStats(2, 1, 1, 1_000L), null),
            vm.state.first { it !is StatsUiState.Loading },
        )
    }

    @Test fun throwingSource_emptyStateAndNonFatal() = runTest {
        val analytics = RecordingAnalytics()
        val boom = IllegalStateException("db")
        val vm = StatsViewModel(FakeSource(main = flow { throw boom }), analytics)
        assertEquals(StatsUiState.Empty, vm.state.first { it !is StatsUiState.Loading })
        // Coroutine stack-trace recovery may hand back a copy of the exception, so compare by type and message.
        assertEquals(1, analytics.nonFatals.size)
        assertEquals("db", analytics.nonFatals.single().message)
    }

    @Test fun cancellation_isRethrown_notReported() = runTest {
        val analytics = RecordingAnalytics()
        val vm = StatsViewModel(FakeSource(main = flow { throw CancellationException("cancelled") }), analytics)
        val seen = mutableListOf<StatsUiState>()
        vm.state.onEach { seen += it }.launchIn(backgroundScope)
        testScheduler.advanceUntilIdle()
        assertTrue(analytics.nonFatals.isEmpty())
        assertEquals(listOf<StatsUiState>(StatsUiState.Loading), seen)
    }
}

@RunWith(RobolectricTestRunner::class)
class StatsScreenTest {
    @get:Rule val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun show(state: StatsUiState) = rule.setContent {
        DartlaneTheme(darkTheme = false) { StatsContent(state = state, onBack = {}) }
    }

    @Test fun empty_showsFriendlyLine() {
        show(StatsUiState.Empty)
        rule.onNodeWithText(context.getString(R.string.stats_empty)).assertExists()
    }

    @Test fun populated_showsNumbersAndSections() {
        show(StatsUiState.Content(TrackStats(3, 2, 4, 1_000L), TrackStats(1, 1, 0, null)))
        rule.onNodeWithText(context.getString(R.string.stats_section_main)).assertExists()
        rule.onNodeWithText(context.getString(R.string.stats_section_expert)).assertExists()
        rule.onNodeWithText("3 levels cleared").assertExists()
        rule.onNodeWithText("2 clean clears").assertExists()
        rule.onNodeWithText("4 bumps in your best runs").assertExists()
        rule.onNodeWithText("1 level cleared").assertExists()
    }
}
