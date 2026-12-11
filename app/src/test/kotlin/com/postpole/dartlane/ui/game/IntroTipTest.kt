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
class IntroTipTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun levelOneTip_showsFirst_hidesAfterTheFirstExit_andNotOnReplay() = runTest(dispatcher) {
        val settings = FakeGameSettings()
        val first = newGameViewModel(level = 1, settings = settings)
        advanceUntilIdle()
        assertTrue(first.state.value!!.showTip)

        first.onTap(1) // a bump: the tip stays
        advanceUntilIdle()
        assertTrue(first.state.value!!.showTip)

        first.onTap(3) // the first exit
        advanceUntilIdle()
        assertFalse(first.state.value!!.showTip)

        val replay = newGameViewModel(level = 1, settings = settings)
        advanceUntilIdle()
        assertFalse(replay.state.value!!.showTip)
    }

    @Test fun levelTwoTip_hasItsOwnFlag() = runTest(dispatcher) {
        val settings = FakeGameSettings()
        val one = newGameViewModel(level = 1, settings = settings)
        advanceUntilIdle()
        one.onTap(3)
        advanceUntilIdle()
        val two = newGameViewModel(level = 2, settings = settings)
        advanceUntilIdle()
        assertTrue(two.state.value!!.showTip)
        assertEquals(com.postpole.dartlane.R.string.tip_level2, tipTextRes(2))
    }

    @Test fun levelFour_hasNoTip() = runTest(dispatcher) {
        val vm = newGameViewModel(level = 4)
        advanceUntilIdle()
        assertFalse(vm.state.value!!.showTip)
        assertNull(tipTextRes(4))
    }
}
