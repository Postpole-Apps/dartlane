package com.postpole.dartlane.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ExpertGeneratorTest {
    @Test fun expertSpec_isAlways6x9_fill70_minDepth10() {
        for (n in listOf(1, 2, 3, 4, 150, 5_000, 9_999)) {
            assertEquals(LevelSpec(6, 9, 0.70, 10), LevelSpec.expert(n))
        }
    }

    @Test fun expertLevels1to200_validate_are6x9_andDeterministic() {
        val generator = LevelGenerator()
        for (n in 1..200) {
            val board = generator.generate(n, Track.EXPERT)
            assertEquals("expert $n", emptyList<LevelError>(), LevelValidator.validate(board))
            assertEquals("expert $n width", 6, board.width)
            assertEquals("expert $n height", 9, board.height)
            assertEquals(
                "expert $n",
                BoardCode.encode(board),
                BoardCode.encode(LevelGenerator().generate(n, Track.EXPERT)),
            )
        }
    }

    @Test fun expertBoardDiffersFromTheMainBoard() {
        val generator = LevelGenerator()
        for (n in listOf(4, 50, 500)) {
            assertNotEquals(
                "level $n",
                BoardCode.encode(generator.generate(n, Track.MAIN)),
                BoardCode.encode(generator.generate(n, Track.EXPERT)),
            )
        }
    }

    @Test fun expertLevels1to3_areGeneratedNotTheHandMadeIntros() {
        val generator = LevelGenerator()
        for (n in 1..3) {
            assertNotEquals(BoardCode.encode(IntroLevels.board(n)), BoardCode.encode(generator.generate(n, Track.EXPERT)))
        }
    }

    @Test fun mainTrackIsUnchangedByTheTrackParameter() {
        val generator = LevelGenerator()
        for (n in listOf(1, 4, 50, 500)) {
            assertEquals(BoardCode.encode(generator.generate(n)), BoardCode.encode(generator.generate(n, Track.MAIN)))
        }
    }
}
