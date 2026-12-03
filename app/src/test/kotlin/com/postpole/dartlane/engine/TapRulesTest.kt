package com.postpole.dartlane.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TapRulesTest {
    @Test fun fullSequence() {
        val s0 = GameState.start(board(CHAIN))
        val (s1, o1) = Rules.tap(s0, 1)
        assertEquals(TapOutcome.Bump(1, 2, 1), o1)
        assertEquals(1, s1.taps)
        assertEquals(1, s1.bumps)
        assertEquals(s0.remaining, s1.remaining)
        assertEquals(s0.exitOrder, s1.exitOrder)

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

    @Test fun exitedDartIsIgnoredWithoutCounterChange() {
        val (s1, _) = Rules.tap(GameState.start(board(CHAIN)), 3)
        val (s2, o) = Rules.tap(s1, 3)
        assertEquals(TapOutcome.Ignored, o)
        assertEquals(s1, s2)
    }

    @Test fun unknownIdIsIgnored() {
        val s = GameState.start(board(CHAIN))
        val (s2, o) = Rules.tap(s, 99)
        assertEquals(TapOutcome.Ignored, o)
        assertEquals(s, s2)
    }
}
