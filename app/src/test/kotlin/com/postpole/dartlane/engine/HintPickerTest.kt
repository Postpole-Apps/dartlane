package com.postpole.dartlane.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HintPickerTest {
    @Test fun chain_firstHintIs3() {
        assertEquals(3, HintPicker.pick(GameState.start(board(CHAIN))))
    }

    @Test fun picksTheFreeDartThatUnblocksTheMost() {
        // Darts 1 and 2 are free. Removing 2 frees both 3 and 4; removing 1 frees nothing.
        val state = GameState.start(board("v1;5x5;1,0,4,L,1|2,4,2,R,1|3,3,2,R,1|4,4,0,D,1"))
        assertEquals(2, HintPicker.pick(state))
    }

    @Test fun tiesGoToTheLowestId() {
        val state = GameState.start(board("v1;3x3;2,0,2,L,1|1,0,0,L,1"))
        assertEquals(1, HintPicker.pick(state))
    }

    @Test fun completeStateGivesNull() {
        val done = GameState.start(board(CHAIN)).copy(remaining = emptySet())
        assertNull(HintPicker.pick(done))
    }

    @Test fun lastDartIsPicked() {
        val state = GameState.start(board(CHAIN)).copy(remaining = setOf(4))
        assertEquals(4, HintPicker.pick(state))
    }

    @Test fun withHintOnlyCountsTheHint() {
        val start = GameState.start(board(CHAIN))
        assertEquals(start.copy(hints = 1), Rules.withHint(start))
    }
}
