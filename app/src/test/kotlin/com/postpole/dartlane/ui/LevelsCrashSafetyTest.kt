package com.postpole.dartlane.ui

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.postpole.dartlane.R
import com.postpole.dartlane.ads.RecordingAnalytics
import com.postpole.dartlane.data.LevelResult
import com.postpole.dartlane.engine.Track
import com.postpole.dartlane.ui.levels.LevelsContent
import com.postpole.dartlane.ui.levels.LevelsLoadFailedState
import com.postpole.dartlane.ui.levels.LevelsSource
import com.postpole.dartlane.ui.levels.LevelsUiState
import com.postpole.dartlane.ui.levels.guardedLevelsState
import com.postpole.dartlane.ui.theme.DartlaneTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private class FakeLevelsSource(
    var results: () -> Flow<List<LevelResult>> = { flowOf(emptyList()) },
    var current: () -> Flow<Int> = { flowOf(1) },
    var saved: () -> Flow<Int?> = { flowOf(null) },
) : LevelsSource {
    override fun currentLevelFor(track: Track) = current()
    override fun resultsFor(track: Track) = results()
    override fun savedGameLevelFor(track: Track) = saved()
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class LevelsCrashSafetyTest {
    @get:Rule val rule = createComposeRule()

    private val analytics = RecordingAnalytics()
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun throwingResultsFlow_fallsBackToLevelOneWithNothingCleared_andRecordsNonFatal() = runTest {
        val source = FakeLevelsSource(results = { flow { throw java.io.IOException("db") } })
        val state = guardedLevelsState(source, Track.MAIN, analytics, MutableStateFlow(0)).first()
        assertEquals(LevelsLoadFailedState, state)
        assertEquals(1, state.currentLevel)
        assertTrue(state.cleared.isEmpty())
        assertTrue(state.loadFailed)
        assertEquals(1, analytics.nonFatals.size)
    }

    @Test fun throwingProgressFlow_andThrowingSavedGameFlow_fallBackToo() = runTest {
        val progress = FakeLevelsSource(current = { flow { throw IllegalStateException("progress") } })
        assertEquals(LevelsLoadFailedState, guardedLevelsState(progress, Track.EXPERT, analytics, MutableStateFlow(0)).first())
        val saved = FakeLevelsSource(saved = { flow { throw IllegalStateException("saved") } })
        assertEquals(LevelsLoadFailedState, guardedLevelsState(saved, Track.MAIN, analytics, MutableStateFlow(0)).first())
        assertEquals(2, analytics.nonFatals.size)
    }

    @Test fun retry_readsAgain_andLeavesTheFailedState() = runTest {
        var broken = true
        val source = FakeLevelsSource(results = { if (broken) flow { throw java.io.IOException("db") } else flowOf(emptyList()) }, current = { flowOf(3) })
        val attempt = MutableStateFlow(0)
        val seen = mutableListOf<LevelsUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            guardedLevelsState(source, Track.MAIN, analytics, attempt).collect { seen += it }
        }
        assertEquals(listOf(LevelsLoadFailedState), seen)
        broken = false
        attempt.value = 1
        assertEquals(2, seen.size)
        assertEquals(3, seen.last().currentLevel)
        assertTrue(!seen.last().loadFailed)
    }

    @Test fun healthyFlows_areUnchanged() = runTest {
        val source = FakeLevelsSource(current = { flowOf(4) })
        val state = guardedLevelsState(source, Track.MAIN, analytics, MutableStateFlow(0)).first()
        assertEquals(LevelsUiState(currentLevel = 4, cleared = emptySet(), savedGameLevel = null), state)
        assertTrue(analytics.nonFatals.isEmpty())
    }

    @Test fun cancellation_propagates_andIsNotRecordedOrTurnedIntoTheErrorState() = runTest {
        var sawCancellation = false
        val source = FakeLevelsSource(
            results = {
                flow {
                    try {
                        awaitCancellation()
                    } catch (e: CancellationException) {
                        sawCancellation = true
                        throw e
                    }
                }
            },
        )
        val seen = mutableListOf<LevelsUiState>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            guardedLevelsState(source, Track.MAIN, analytics, MutableStateFlow(0)).collect { seen += it }
        }
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
        assertTrue(sawCancellation)
        assertTrue(seen.isEmpty())
        assertTrue(analytics.nonFatals.isEmpty())
    }

    @Test fun errorState_rendersMessageLevelOneAndRetry() {
        var retried = 0
        rule.setContent {
            DartlaneTheme(darkTheme = false) {
                LevelsContent(
                    state = LevelsLoadFailedState,
                    onOpenSettings = {},
                    onOpenLevel = {},
                    onRetry = { retried++ },
                )
            }
        }
        rule.onNodeWithText(context.getString(R.string.levels_load_failed)).assertExists()
        rule.onNodeWithText(context.getString(R.string.continue_level_format, 1)).assertExists()
        rule.onNodeWithText(context.getString(R.string.levels_loading)).assertDoesNotExist()
        rule.onNodeWithText(context.getString(R.string.levels_retry)).performClick()
        assertEquals(1, retried)
    }
}
