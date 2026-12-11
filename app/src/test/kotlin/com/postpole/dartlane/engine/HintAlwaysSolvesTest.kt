package com.postpole.dartlane.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HintAlwaysSolvesTest {
    @Test fun followingHintsClearsEveryLevelWithoutBumps() {
        val generator = LevelGenerator()
        for (level in 1..500) {
            var state = GameState.start(generator.generate(level))
            var steps = 0
            while (!state.isComplete) {
                val id = HintPicker.pick(state)
                assertNotNull("level $level: no hint on an incomplete board", id)
                val (next, outcome) = Rules.tap(state, id!!)
                assertTrue("level $level: hint $id was blocked ($outcome)", outcome is TapOutcome.Exit)
                state = next
                assertTrue("level $level: too many steps", ++steps <= state.board.darts.size)
            }
            assertEquals("level $level bumps", 0, state.bumps)
            assertEquals("level $level taps", state.board.darts.size, state.taps)
        }
    }
}
