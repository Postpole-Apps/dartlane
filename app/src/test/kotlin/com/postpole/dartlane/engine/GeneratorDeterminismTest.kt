package com.postpole.dartlane.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class GeneratorDeterminismTest {
    private val levels = listOf(4, 37, 151, 999, 9_999)

    @Test fun sameLevelSameBoard() {
        val generator = LevelGenerator()
        for (n in levels) {
            assertEquals(BoardCode.encode(generator.generate(n)), BoardCode.encode(generator.generate(n)))
        }
    }

    @Test fun freshInstanceSameBoard() {
        for (n in levels) {
            assertEquals(
                BoardCode.encode(LevelGenerator().generate(n)),
                BoardCode.encode(LevelGenerator().generate(n)),
            )
        }
    }

    @Test fun outOfRangeThrows() {
        assertThrows(IllegalArgumentException::class.java) { LevelGenerator().generate(0) }
        assertThrows(IllegalArgumentException::class.java) { LevelGenerator().generate(10_000) }
    }
}
