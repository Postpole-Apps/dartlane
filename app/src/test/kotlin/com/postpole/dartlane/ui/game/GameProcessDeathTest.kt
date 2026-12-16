package com.postpole.dartlane.ui.game

import com.postpole.dartlane.analytics.AnalyticsEvents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The system can kill the process while the game is in the background. The only thing that survives
 * is what the stop-time save wrote, so a fresh view model built on the same storage must resume to the
 * same board, counts and undo stack.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GameProcessDeathTest {
    private val dispatcher = StandardTestDispatcher()

    /** The intro tip's "seen" flag lives on the device, so every view model sees the same one. */
    private val settings = FakeGameSettings()

    private fun vm(progress: com.postpole.dartlane.data.GameProgress, analytics: RecordingAnalytics = RecordingAnalytics()) =
        newGameViewModel(level = 1, progress = progress, analytics = analytics, settings = settings)

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    /** What the save persists; the hint on screen and the last tap result are not part of it. */
    private fun GameUiState.persisted() = copy(hintDartId = null, hintTick = 0, lastResult = TapResult.None)

    @Test fun resumedStateEqualsTheSavedOne() = runTest(dispatcher) {
        val progress = FakeProgress()
        val first = vm(progress)
        advanceUntilIdle()
        first.onTap(1) // bump
        first.onTap(3)
        first.onTap(2)
        first.onUndo()
        first.onHint()
        advanceUntilIdle()
        first.onStop()
        advanceUntilIdle()
        val saved = first.state.value!!

        val analytics = RecordingAnalytics()
        val resumed = vm(progress, analytics)
        advanceUntilIdle()

        assertEquals(saved.persisted(), resumed.state.value!!.persisted())
        assertEquals(setOf(1, 2, 4), resumed.state.value!!.remaining)
        assertEquals(3, resumed.state.value!!.taps)
        assertEquals(1, resumed.state.value!!.bumps)
        assertEquals(1, progress.saves.last().second.hints)
        assertEquals(listOf(3), progress.saves.last().second.exitOrder)
        assertEquals("yes", analytics.events.single { it.name == AnalyticsEvents.LEVEL_START }.params["resumed"])

        // The undo stack came back too: the resumed game undoes the same dart and no more.
        resumed.onUndo()
        assertEquals(setOf(1, 2, 3, 4), resumed.state.value!!.remaining)
        assertEquals(false, resumed.state.value!!.canUndo)
    }

    @Test fun stopWithoutAnyChange_resumesTheSameBoard() = runTest(dispatcher) {
        val progress = FakeProgress()
        val first = vm(progress)
        advanceUntilIdle()
        first.onTap(3)
        advanceUntilIdle() // the debounced save
        first.onStop()
        first.onStop() // a second stop has nothing new to write
        advanceUntilIdle()
        assertEquals(1, progress.saves.size)
        val resumed = vm(progress)
        advanceUntilIdle()
        assertEquals(first.state.value!!.persisted(), resumed.state.value!!.persisted())
    }

    @Test fun failedSaveThenSuccessfulOne_resumesTheLatestState() = runTest(dispatcher) {
        val progress = ThrowingProgress(failSave = true)
        val analytics = RecordingAnalytics()
        val first = vm(progress, analytics)
        advanceUntilIdle()
        first.onTap(3)
        first.onStop() // the save fails: nothing stored, the change stays pending
        advanceUntilIdle()
        assertTrue(progress.inner.saves.isEmpty())
        assertEquals(1, analytics.nonFatals.size)

        // The failed save is retried at the next stop, even with no new move...
        progress.failSave = false
        first.onStop()
        advanceUntilIdle()
        assertEquals(1, progress.inner.saves.size)
        assertEquals(listOf(3), progress.inner.saves.single().second.exitOrder)

        // ...and a later move after another failure is stored with everything before it.
        progress.failSave = true
        first.onTap(2)
        first.onStop()
        advanceUntilIdle()
        progress.failSave = false
        first.onTap(1)
        first.onStop()
        advanceUntilIdle()

        val resumed = vm(progress)
        advanceUntilIdle()
        assertEquals(first.state.value!!.persisted(), resumed.state.value!!.persisted())
        assertEquals(setOf(4), resumed.state.value!!.remaining)
        assertEquals(listOf(3, 2, 1), progress.inner.saves.last().second.exitOrder)
    }

    @Test fun killedBeforeAnySuccessfulSave_startsTheBoardFresh() = runTest(dispatcher) {
        val progress = ThrowingProgress(failSave = true)
        val first = vm(progress)
        advanceUntilIdle()
        first.onTap(3)
        first.onStop()
        advanceUntilIdle()
        // Process dies here. The saved game is missing, so the player gets the untouched board.
        progress.failSave = false
        val fresh = vm(progress)
        advanceUntilIdle()
        assertEquals(4, fresh.state.value!!.remaining.size)
        assertEquals(0, fresh.state.value!!.taps)
    }
}
