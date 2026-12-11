package com.postpole.dartlane.ui.game

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

@OptIn(ExperimentalCoroutinesApi::class)
class HapticsSettingTest {
    private val dispatcher = StandardTestDispatcher()
    private val env = GameTestEnv()
    private val calls = CopyOnWriteArrayList<HapticKind>()
    private val sink = HapticSink { calls.add(it) }

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() {
        env.close()
        Dispatchers.resetMain()
    }

    @Test fun defaultIsOn() = runTest(dispatcher) {
        assertTrue(env.settings.hapticsEnabled.first())
        val vm = newGameViewModel(level = 4, env = env)
        advanceUntilIdle()
        assertTrue(vm.hapticsEnabled.value)
    }

    @Test fun whenOn_exitAndBumpVibrate_restoreDoesNot() {
        dispatchHaptic(true, GameEffect.Exit(3, 4), sink)
        dispatchHaptic(true, GameEffect.Bump(1, 2, 0), sink)
        dispatchHaptic(true, GameEffect.Restore(3), sink)
        assertEquals(listOf(HapticKind.Exit, HapticKind.Bump), calls.toList())
    }

    @Test fun whenOff_theSeamIsNeverCalled() = runTest(dispatcher) {
        env.settings.setHapticsEnabled(false)
        val vm = newGameViewModel(level = 4, env = env)
        val seen = CopyOnWriteArrayList<GameEffect>()
        advanceUntilIdle()
        backgroundScope.launch(dispatcher) { vm.effects.collect { seen.add(it) } }
        runCurrent()
        assertFalse(vm.hapticsEnabled.value)

        vm.onTap(1) // bump
        vm.onTap(3) // exit
        runCurrent()
        assertEquals(2, seen.size)
        seen.forEach { dispatchHaptic(vm.hapticsEnabled.value, it, sink) }
        assertTrue(calls.isEmpty())
    }
}
