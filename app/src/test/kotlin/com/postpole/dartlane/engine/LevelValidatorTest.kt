package com.postpole.dartlane.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LevelValidatorTest {
    private val ok = Dart(1, Cell(1, 1), Dir.RIGHT, 1)

    private fun b(w: Int, h: Int, vararg d: Dart) = Board(w, h, d.toList())

    @Test fun chainIsValid() = assertTrue(validate(board(CHAIN)).isEmpty())

    @Test fun sizeTooSmall() = assertTrue(LevelError.SIZE_OUT_OF_RANGE in validate(b(3, 4, ok)))

    @Test fun sizeTooLarge() = assertTrue(LevelError.SIZE_OUT_OF_RANGE in validate(b(4, 11, ok)))

    @Test fun noDarts() = assertEquals(listOf(LevelError.NO_DARTS), validate(b(4, 4)))

    @Test fun duplicateId() =
        assertTrue(LevelError.DUPLICATE_ID in validate(b(4, 4, ok, Dart(1, Cell(2, 3), Dir.UP, 1))))

    @Test fun lengthZero() =
        assertTrue(LevelError.LENGTH_OUT_OF_RANGE in validate(b(4, 4, Dart(1, Cell(1, 1), Dir.UP, 0))))

    @Test fun lengthFour() =
        assertTrue(LevelError.LENGTH_OUT_OF_RANGE in validate(b(4, 4, Dart(1, Cell(3, 1), Dir.RIGHT, 4))))

    @Test fun outOfBounds() =
        assertTrue(LevelError.OUT_OF_BOUNDS in validate(b(4, 4, Dart(1, Cell(0, 0), Dir.RIGHT, 2))))

    @Test fun overlap() =
        assertTrue(LevelError.OVERLAP in validate(b(4, 4, ok, Dart(2, Cell(1, 1), Dir.DOWN, 1))))

    @Test fun deadlockIsUnsolvable() = assertEquals(listOf(LevelError.UNSOLVABLE), validate(board(DEADLOCK)))
}
