package com.postpole.dartlane.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HintPickerTest {
    @Test fun chain_firstHintIs3() {
        assertEquals(3, HintPicker.pick(GameState.start(board(CHAIN))))
    }

    @Test fun picksTheFreeDartThatUnblocksTheMost() {
        // Darts 1 and 2 are free. Dart 2 sits in the lanes of darts 3 and 4, dart 1 blocks nobody,
        // so 2 wins although 1 has the lower id.
        val state = GameState.start(board("v1;4x4;1,3,3,R,1|2,2,1,U,1|3,0,1,R,1|4,2,3,U,1"))
        assertEquals(2, HintPicker.pick(state))
    }

    @Test fun tiesGoToTheLowestId() {
        // Two lone darts that both face their edge: nothing to unblock, so the count ties at 0.
        val state = GameState.start(board("v1;4x4;7,0,0,L,1|3,3,3,R,1"))
        assertEquals(3, HintPicker.pick(state))
    }

    @Test fun aCompleteStateGivesNull() {
        val done = GameState.start(board(CHAIN)).copy(remaining = emptySet())
        assertNull(HintPicker.pick(done))
    }

    @Test fun oneDartLeft_isPicked() {
        val one = GameState.start(board(CHAIN)).copy(remaining = setOf(2))
        assertEquals(2, HintPicker.pick(one))
    }
}
