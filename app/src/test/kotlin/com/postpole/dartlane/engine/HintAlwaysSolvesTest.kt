package com.postpole.dartlane.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HintAlwaysSolvesTest {
    @Test fun followingHintsClearsEveryLevelWithoutABump() {
        val generator = LevelGenerator()
        for (level in 1..500) {
            var state = GameState.start(generator.generate(level))
            var guard = state.remaining.size
            while (!state.isComplete) {
                assertTrue("level $level: hints did not finish", guard-- > 0)
                val id = HintPicker.pick(state)
                assertTrue("level $level: no hint on an unfinished board", id != null)
                val (next, outcome) = Rules.tap(state, id!!)
                assertTrue("level $level: hint $id is blocked ($outcome)", outcome is TapOutcome.Exit)
                state = next
            }
            assertEquals("level $level bumps", 0, state.bumps)
        }
    }
}
