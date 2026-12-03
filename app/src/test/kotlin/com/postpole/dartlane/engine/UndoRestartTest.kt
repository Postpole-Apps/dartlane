package com.postpole.dartlane.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UndoRestartTest {
    private val start = GameState.start(board(CHAIN))

    @Test
    fun undoRestoresLastExit() {
        val (s1, _) = Rules.tap(start, 3)
        val (s2, _) = Rules.tap(s1, 2)
        val u = Rules.undo(s2)!!
        assertEquals(setOf(1, 2, 4), u.remaining)
        assertEquals(listOf(3), u.exitOrder)
        assertEquals(1, u.undos)
        assertEquals(s2.taps, u.taps)
        assertEquals(s2.bumps, u.bumps)
    }

    @Test
    fun undoOnFreshStateIsNull() {
        assertNull(Rules.undo(start))
    }

    @Test
    fun restartZeroesEverything() {
        val (s1, _) = Rules.tap(start, 1)
        val (s2, _) = Rules.tap(s1, 3)
        val s3 = Rules.undo(s2)!!
        assertEquals(start, Rules.restart(s3))
    }

    @Test
    fun undoAfterRestartIsNull() {
        val (s1, _) = Rules.tap(start, 3)
        assertNull(Rules.undo(Rules.restart(s1)))
    }
}
