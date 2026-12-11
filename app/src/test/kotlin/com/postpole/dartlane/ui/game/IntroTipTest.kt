package com.postpole.dartlane.ui.game

import com.postpole.dartlane.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IntroTipTest {
    private val dispatcher = StandardTestDispatcher()
    private val env = GameTestEnv()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() {
        env.close()
        Dispatchers.resetMain()
    }

    @Test fun level1Tip_showsFirst_hidesAfterTheFirstExit_andNotOnReplay() = runTest(dispatcher) {
        val first = newGameViewModel(level = 1, env = env)
        advanceUntilIdle()
        assertEquals(1, first.state.value!!.tipLevel)

        // A bump is not an exit: the tip stays.
        first.onTap(1)
        assertEquals(1, first.state.value!!.tipLevel)

        first.onTap(3)
        advanceUntilIdle()
        assertNull(first.state.value!!.tipLevel)

        val replay = newGameViewModel(level = 1, env = env)
        advanceUntilIdle()
        assertNull(replay.state.value!!.tipLevel)
    }

    @Test fun level2HasItsOwnTipFlag() = runTest(dispatcher) {
        val one = newGameViewModel(level = 1, env = env)
        advanceUntilIdle()
        one.onTap(3)
        advanceUntilIdle()

        val two = newGameViewModel(level = 2, env = env)
        advanceUntilIdle()
        assertEquals(2, two.state.value!!.tipLevel)
        two.onTap(3)
        advanceUntilIdle()
        assertNull(two.state.value!!.tipLevel)
    }

    @Test fun level4HasNoTip() = runTest(dispatcher) {
        for (level in listOf(3, 4, 5)) {
            val vm = newGameViewModel(level = level, env = env)
            advanceUntilIdle()
            assertNull("level $level", vm.state.value!!.tipLevel)
        }
    }

    @Test fun tipTextsExistOnlyForLevels1And2() {
        assertEquals(R.string.tip_level1, introTipText(1))
        assertEquals(R.string.tip_level2, introTipText(2))
        assertNull(introTipText(3))
        assertNull(introTipText(4))
    }
}
