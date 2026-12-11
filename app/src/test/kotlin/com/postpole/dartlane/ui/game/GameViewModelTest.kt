package com.postpole.dartlane.ui.game

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GameViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun chainBoard_oneBumpThenComplete() = runTest(dispatcher) {
        val progress = FakeProgress()
        val hooks = CountingHooks()
        val vm = newGameViewModel(level = 3, progress = progress, hooks = hooks)
        advanceUntilIdle()
        assertEquals(4, vm.state.value!!.remaining.size)

        CHAIN_SOLUTION.forEach { vm.onTap(it) }
        val before = vm.state.value!!
        assertEquals(5, before.taps)
        assertEquals(1, before.bumps)
        assertTrue(before.remaining.isEmpty())
        // The card waits for the last slide to finish.
        assertFalse(before.cleared)
        assertTrue(progress.clears.isEmpty())

        advanceUntilIdle()
        assertTrue(vm.state.value!!.cleared)
        assertEquals(listOf(Clear(level = 3, taps = 5, bumps = 1, hints = 0)), progress.clears.toList())
        assertEquals(listOf(3), hooks.cleared.toList())
    }

    @Test fun reducedMotion_showsTheCardWithoutWaiting() = runTest(dispatcher) {
        val vm = newGameViewModel(level = 2)
        vm.reducedMotion = true
        advanceUntilIdle()
        CHAIN_SOLUTION.forEach { vm.onTap(it) }
        runCurrent()
        assertTrue(vm.state.value!!.cleared)
    }

    @Test fun doubleTapOnOneDart_isIgnored() = runTest(dispatcher) {
        val vm = newGameViewModel(level = 1)
        advanceUntilIdle()
        vm.onTap(3)
        vm.onTap(3)
        assertEquals(1, vm.state.value!!.taps)
        assertEquals(3, vm.state.value!!.remaining.size)
    }

    @Test fun undoAndRestartEnablementFollowTheRules() = runTest(dispatcher) {
        val vm = newGameViewModel(level = 1)
        advanceUntilIdle()
        vm.state.value!!.let {
            assertFalse(it.canUndo)
            assertFalse(it.canRestart)
        }

        vm.onTap(1) // a bump: counted, nothing to undo, restart is allowed
        vm.state.value!!.let {
            assertFalse(it.canUndo)
            assertTrue(it.canRestart)
        }

        vm.onTap(3)
        assertTrue(vm.state.value!!.canUndo)

        vm.onUndo()
        vm.state.value!!.let {
            assertFalse(it.canUndo)
            assertEquals(4, it.remaining.size)
            assertEquals(2, it.taps)
        }

        vm.onTap(3)
        vm.onRestart()
        vm.state.value!!.let {
            assertFalse(it.canUndo)
            assertFalse(it.canRestart)
            assertEquals(0, it.taps)
            assertEquals(4, it.remaining.size)
        }
    }

    @Test fun lastExit_blocksUndoAndRestart() = runTest(dispatcher) {
        val vm = newGameViewModel(level = 1)
        advanceUntilIdle()
        listOf(3, 2, 1, 4).forEach { vm.onTap(it) }
        vm.state.value!!.let {
            assertFalse(it.canUndo)
            assertFalse(it.canRestart)
        }
        vm.onUndo()
        assertTrue(vm.state.value!!.remaining.isEmpty())
    }

    @Test fun nextLevelIsOfferedExceptAtTheLastLevel() = runTest(dispatcher) {
        val first = newGameViewModel(level = 9_998)
        val last = newGameViewModel(level = 9_999)
        advanceUntilIdle()
        assertTrue(first.state.value!!.hasNext)
        assertFalse(last.state.value!!.hasNext)
    }

    @Test fun effectsDescribeEachTap() = runTest(dispatcher) {
        val vm = newGameViewModel(level = 1)
        advanceUntilIdle()
        val seen = mutableListOf<GameEffect>()
        backgroundScope.launch(dispatcher) { vm.effects.collect { seen.add(it) } }
        runCurrent()
        vm.onTap(1)
        vm.onTap(3)
        vm.onUndo()
        runCurrent()
        assertNotNull(seen.firstOrNull { it is GameEffect.Bump && it.gap == 1 && it.blockerId == 2 })
        assertNotNull(seen.firstOrNull { it is GameEffect.Exit && it.dartId == 3 })
        assertNotNull(seen.firstOrNull { it is GameEffect.Restore && it.dartId == 3 })
    }
}
