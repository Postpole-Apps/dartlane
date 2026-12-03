package com.postpole.dartlane.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IntroLevelsTest {
    @Test fun introCodesDecodeAndValidate() {
        for (level in 1..3) {
            val decoded = BoardCode.decode(IntroLevels.code(level))
            assertTrue(decoded is DecodeResult.Ok)
            assertTrue(LevelValidator.validate((decoded as DecodeResult.Ok).board).isEmpty())
        }
    }

    @Test fun introDepths() {
        assertEquals(1, Solver.solve(IntroLevels.board(1)).depth)
        assertEquals(2, Solver.solve(IntroLevels.board(2)).depth)
        assertEquals(4, Solver.solve(IntroLevels.board(3)).depth)
    }
}
