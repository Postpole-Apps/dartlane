package com.postpole.dartlane.ui.game

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HintFlowTest {
    private val dispatcher = StandardTestDispatcher()
    private val env = GameTestEnv()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() {
        env.close()
        Dispatchers.resetMain()
    }

    @Test fun hintOnLevel4_usesOneFreeHintAndPointsAtTheSafeDart() = runTest(dispatcher) {
        val analytics = RecordingAnalytics()
        val vm = newGameViewModel(level = 4, analytics = analytics, env = env)
        advanceUntilIdle()
        assertEquals(3, vm.state.value!!.hintsLeft)

        vm.onHint()
        advanceUntilIdle()
        val state = vm.state.value!!
        assertEquals(3, state.hintDartId)
        assertEquals(2, state.hintsLeft)
        val used = analytics.events.single { it.name == "hint_used" }
        assertEquals(mapOf("level_band" to "1_10", "source" to "free"), used.params)
    }

    @Test fun askingAgainWhileShown_repeatsTheHintAndUsesNothing() = runTest(dispatcher) {
        val vm = newGameViewModel(level = 4, env = env)
        advanceUntilIdle()
        vm.onHint()
        advanceUntilIdle()
        val first = vm.state.value!!
        vm.onHint()
        advanceUntilIdle()
        val again = vm.state.value!!
        assertEquals(first.hintDartId, again.hintDartId)
        assertEquals(2, again.hintsLeft)
        assertTrue(again.hintNonce > first.hintNonce)
        assertEquals(2, env.allowance.remainingNow())
    }

    @Test fun theHighlightEndsOnTapUndoOrRestart() = runTest(dispatcher) {
        val vm = newGameViewModel(level = 4, env = env)
        advanceUntilIdle()

        vm.onHint()
        advanceUntilIdle()
        vm.onTap(3)
        assertNull(vm.state.value!!.hintDartId)

        vm.onHint()
        advanceUntilIdle()
        vm.onUndo()
        assertNull(vm.state.value!!.hintDartId)

        vm.onTap(3)
        vm.onHint()
        advanceUntilIdle()
        vm.onRestart()
        assertNull(vm.state.value!!.hintDartId)
    }

    @Test fun whenNoneAreLeft_theSheetOpensAndHintsOutIsLogged() = runTest(dispatcher) {
        val analytics = RecordingAnalytics()
        val vm = newGameViewModel(level = 4, analytics = analytics, env = env)
        advanceUntilIdle()
        for (id in listOf(3, 2, 1)) {
            vm.onHint()
            advanceUntilIdle()
            assertEquals(id, vm.state.value!!.hintDartId)
            vm.onTap(id)
        }
        assertEquals(0, vm.state.value!!.hintsLeft)
        assertFalse(vm.state.value!!.hintsOutVisible)

        vm.onHint()
        advanceUntilIdle()
        val state = vm.state.value!!
        assertTrue(state.hintsOutVisible)
        assertNull(state.hintDartId)
        assertEquals(1, analytics.events.count { it.name == "hints_out" })
        assertEquals(3, analytics.events.count { it.name == "hint_used" })

        vm.onHintsOutDismissed()
        assertFalse(vm.state.value!!.hintsOutVisible)
    }

    @Test fun levelsOneToThree_areUnlimitedAndNeverConsume() = runTest(dispatcher) {
        for (level in 1..3) {
            val analytics = RecordingAnalytics()
            val vm = newGameViewModel(level = level, analytics = analytics, env = env)
            advanceUntilIdle()
            assertNull(vm.state.value!!.hintsLeft)
            for (id in listOf(3, 2, 1)) {
                vm.onHint()
                advanceUntilIdle()
                assertEquals(id, vm.state.value!!.hintDartId)
                vm.onTap(id)
            }
            vm.onHint()
            advanceUntilIdle()
            assertEquals(4, vm.state.value!!.hintDartId)
            assertFalse(vm.state.value!!.hintsOutVisible)
            assertEquals(
                listOf("intro", "intro", "intro", "intro"),
                analytics.events.filter { it.name == "hint_used" }.map { it.params["source"] },
            )
        }
        assertEquals(3, env.allowance.remainingNow())
    }

    @Test fun hintsAreCountedWithTheClear() = runTest(dispatcher) {
        val progress = FakeProgress()
        val vm = newGameViewModel(level = 4, progress = progress, env = env)
        vm.reducedMotion = true
        advanceUntilIdle()
        for (id in listOf(3, 2, 1, 4)) {
            vm.onHint()
            advanceUntilIdle()
            vm.onTap(id)
        }
        advanceUntilIdle()
        assertEquals(listOf(Clear(level = 4, taps = 4, bumps = 0, hints = 3)), progress.clears.toList())
    }
}
