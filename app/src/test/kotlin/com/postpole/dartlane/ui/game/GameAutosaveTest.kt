package com.postpole.dartlane.ui.game

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GameAutosaveTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun exit_savesAfterTheDebounce() = runTest(dispatcher) {
        val progress = FakeProgress()
        val vm = newGameViewModel(level = 4, progress = progress)
        advanceUntilIdle()
        vm.onTap(3)
        advanceTimeBy(299)
        runCurrent()
        assertTrue(progress.saves.isEmpty())
        advanceTimeBy(1)
        runCurrent()
        assertEquals(1, progress.saves.size)
        assertEquals(4, progress.saves.single().first)
    }

    @Test fun twoQuickExits_saveOnceWithTheLatestState() = runTest(dispatcher) {
        val progress = FakeProgress()
        val vm = newGameViewModel(level = 4, progress = progress)
        advanceUntilIdle()
        vm.onTap(3)
        advanceTimeBy(200)
        vm.onTap(2)
        advanceUntilIdle()
        assertEquals(1, progress.saves.size)
        assertEquals(listOf(3, 2), progress.saves.single().second.exitOrder)
    }

    @Test fun openingABoardAndLeavingSavesNothing() = runTest(dispatcher) {
        val progress = FakeProgress()
        val vm = newGameViewModel(level = 4, progress = progress)
        advanceUntilIdle()
        vm.onStop()
        advanceUntilIdle()
        assertTrue(progress.saves.isEmpty())
    }

    @Test fun onStop_savesImmediately_andAResumedViewModelMatches() = runTest(dispatcher) {
        val progress = FakeProgress()
        val vm = newGameViewModel(level = 4, progress = progress)
        advanceUntilIdle()
        vm.onTap(1) // bump: counted, saved with the next save
        vm.onTap(3)
        vm.onStop()
        runCurrent()
        assertEquals(1, progress.saves.size)

        val resumed = newGameViewModel(level = 4, progress = progress)
        advanceUntilIdle()
        val before = vm.state.value!!
        val after = resumed.state.value!!
        assertEquals(before.remaining, after.remaining)
        assertEquals(before.taps, after.taps)
        assertEquals(before.bumps, after.bumps)
        assertEquals(2, after.taps)
        assertEquals(1, after.bumps)
    }

    @Test fun failedLoad_fallsBackToAFreshBoard_andRecordsNonFatal() = runTest(dispatcher) {
        val analytics = RecordingAnalytics()
        val vm = newGameViewModel(level = 4, progress = ThrowingProgress(failLoad = true), analytics = analytics)
        advanceUntilIdle()
        val state = vm.state.value!!
        assertEquals(setOf(1, 2, 3, 4), state.remaining)
        assertEquals(1, analytics.nonFatals.size)
        assertTrue(!vm.loadFailed.value)
        vm.onTap(3)
        assertEquals(setOf(1, 2, 4), vm.state.value!!.remaining)
    }

    @Test fun failingBoard_showsTheErrorState_notASpinner() = runTest(dispatcher) {
        val analytics = RecordingAnalytics()
        val vm = newGameViewModel(level = 4, analytics = analytics, source = ThrowingLevelSource())
        advanceUntilIdle()
        assertTrue(vm.loadFailed.value)
        assertEquals(null, vm.state.value)
        assertEquals(1, analytics.nonFatals.size)
        vm.onTap(3)
        vm.onStop()
        advanceUntilIdle()
    }

    @Test fun failedSave_recordsNonFatal_andTheNextSaveRetries() = runTest(dispatcher) {
        val analytics = RecordingAnalytics()
        val progress = ThrowingProgress(failSave = true)
        val vm = newGameViewModel(level = 4, progress = progress, analytics = analytics)
        advanceUntilIdle()
        vm.onTap(3)
        advanceUntilIdle()
        assertEquals(1, analytics.nonFatals.size)
        assertTrue(progress.inner.saves.isEmpty())
        progress.failSave = false
        vm.onStop()
        advanceUntilIdle()
        assertEquals(1, progress.inner.saves.size)
        assertEquals(1, analytics.nonFatals.size)
    }

    @Test fun failedSaveOnStop_doesNotCrash() = runTest(dispatcher) {
        val analytics = RecordingAnalytics()
        val vm = newGameViewModel(level = 4, progress = ThrowingProgress(failSave = true), analytics = analytics)
        advanceUntilIdle()
        vm.onTap(3)
        vm.onStop()
        advanceUntilIdle()
        assertTrue(analytics.nonFatals.isNotEmpty())
    }

    @Test fun cancellationDuringLoad_isNotSwallowed() = runTest(dispatcher) {
        val analytics = RecordingAnalytics()
        val vm = newGameViewModel(
            level = 4,
            progress = ThrowingProgress(failLoad = true, error = kotlinx.coroutines.CancellationException("cancelled")),
            analytics = analytics,
        )
        advanceUntilIdle()
        assertTrue(analytics.nonFatals.isEmpty())
        assertEquals(null, vm.state.value)
        assertTrue(!vm.loadFailed.value)
    }

    @Test fun nothingIsSavedOnceTheLevelIsCleared() = runTest(dispatcher) {
        val progress = FakeProgress()
        val vm = newGameViewModel(level = 4, progress = progress)
        advanceUntilIdle()
        listOf(3, 2, 1, 4).forEach { vm.onTap(it) }
        vm.onStop()
        advanceUntilIdle()
        assertTrue(progress.saves.isEmpty())
        assertEquals(1, progress.clears.size)
    }
}
