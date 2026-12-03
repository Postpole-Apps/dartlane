package com.postpole.dartlane.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class UndoRestartTest {
    private fun afterExits(): GameState {
        var s = GameState.start(board(CHAIN))
        s = Rules.tap(s, 3).first
        s = Rules.tap(s, 2).first
        return s
    }

    @Test fun undoRestoresLastExit() {
        val s = afterExits()
        val u = Rules.undo(s)
        assertNotNull(u)
        assertEquals(setOf(1, 2, 4), u!!.remaining)
        assertEquals(listOf(3), u.exitOrder)
        assertEquals(1, u.undos)
        assertEquals(s.taps, u.taps)
        assertEquals(s.bumps, u.bumps)
    }

    @Test fun undoOnFreshStateIsNull() {
        assertNull(Rules.undo(GameState.start(board(CHAIN))))
    }

    @Test fun restartZeroesEverything() {
        val s = Rules.tap(Rules.undo(afterExits())!!, 1).first
        val r = Rules.restart(s)
        assertEquals(GameState.start(board(CHAIN)), r)
        assertEquals(setOf(1, 2, 3, 4), r.remaining)
        assertEquals(0, r.taps + r.bumps + r.undos)
        assertNull(Rules.undo(r))
    }
}
