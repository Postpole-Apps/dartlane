package com.postpole.dartlane.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TapRulesTest {
    private val start = GameState.start(board(CHAIN))

    @Test
    fun bumpThenFullSolve() {
        val (s1, o1) = Rules.tap(start, 1)
        assertEquals(TapOutcome.Bump(1, 2, 1), o1)
        assertEquals(1, s1.taps)
        assertEquals(1, s1.bumps)
        assertEquals(start.remaining, s1.remaining)
        assertTrue(s1.exitOrder.isEmpty())

        val (s2, o2) = Rules.tap(s1, 3)
        assertEquals(TapOutcome.Exit(3, 4), o2)
        val (s3, o3) = Rules.tap(s2, 2)
        assertTrue(o3 is TapOutcome.Exit)
        val (s4, o4) = Rules.tap(s3, 1)
        assertTrue(o4 is TapOutcome.Exit)
        val (s5, o5) = Rules.tap(s4, 4)
        assertTrue(o5 is TapOutcome.Exit)
        assertTrue(s5.isComplete)
        assertEquals(listOf(3, 2, 1, 4), s5.exitOrder)

        val (s6, o6) = Rules.tap(s5, 3)
        assertEquals(TapOutcome.Ignored, o6)
        assertEquals(s5, s6)
    }

    @Test
    fun exitedAndUnknownDartsAreIgnoredWithoutCounting() {
        val (s1, _) = Rules.tap(start, 3)
        val (s2, o2) = Rules.tap(s1, 3)
        assertEquals(TapOutcome.Ignored, o2)
        assertEquals(s1, s2)
        val (s3, o3) = Rules.tap(s1, 99)
        assertEquals(TapOutcome.Ignored, o3)
        assertEquals(s1, s3)
    }

    @Test
    fun edgeDartTravelEqualsLength() {
        val b = Board(4, 4, listOf(Dart(1, Cell(3, 0), Dir.RIGHT, 2)))
        val (_, o) = Rules.tap(GameState.start(b), 1)
        assertEquals(TapOutcome.Exit(1, 2), o)
    }
}
