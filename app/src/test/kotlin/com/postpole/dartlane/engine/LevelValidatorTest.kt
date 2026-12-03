package com.postpole.dartlane.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LevelValidatorTest {
    private fun dart(id: Int, x: Int, y: Int, dir: Dir = Dir.RIGHT, length: Int = 1) =
        Dart(id, Cell(x, y), dir, length)

    private fun errors(b: Board) = LevelValidator.validate(b)

    @Test
    fun chainIsValid() {
        assertTrue(errors(board(CHAIN)).isEmpty())
    }

    @Test
    fun sizeOutOfRange() {
        assertTrue(LevelError.SIZE_OUT_OF_RANGE in errors(Board(3, 4, listOf(dart(1, 3, 0)))))
        assertTrue(LevelError.SIZE_OUT_OF_RANGE in errors(Board(4, 3, listOf(dart(1, 3, 0)))))
        assertTrue(LevelError.SIZE_OUT_OF_RANGE in errors(Board(11, 4, listOf(dart(1, 3, 0)))))
        assertTrue(LevelError.SIZE_OUT_OF_RANGE in errors(Board(4, 11, listOf(dart(1, 3, 0)))))
        assertTrue(errors(Board(4, 4, listOf(dart(1, 3, 0)))).isEmpty())
        assertTrue(errors(Board(10, 10, listOf(dart(1, 9, 0)))).isEmpty())
    }

    @Test
    fun noDarts() {
        assertEquals(listOf(LevelError.NO_DARTS), errors(Board(4, 4, emptyList())))
    }

    @Test
    fun duplicateId() {
        assertEquals(
            listOf(LevelError.DUPLICATE_ID),
            errors(Board(4, 4, listOf(dart(1, 3, 0), dart(1, 3, 2)))),
        )
    }

    @Test
    fun lengthOutOfRange() {
        assertTrue(LevelError.LENGTH_OUT_OF_RANGE in errors(Board(4, 4, listOf(dart(1, 3, 0, length = 0)))))
        assertTrue(LevelError.LENGTH_OUT_OF_RANGE in errors(Board(4, 4, listOf(dart(1, 3, 0, length = 4)))))
        assertTrue(errors(Board(4, 4, listOf(dart(1, 3, 0, length = 3)))).isEmpty())
    }

    @Test
    fun outOfBounds() {
        assertEquals(
            listOf(LevelError.OUT_OF_BOUNDS),
            errors(Board(4, 4, listOf(dart(1, 4, 0)))),
        )
        assertEquals(
            listOf(LevelError.OUT_OF_BOUNDS),
            errors(Board(4, 4, listOf(dart(1, 1, 0, length = 3)))),
        )
    }

    @Test
    fun overlap() {
        assertEquals(
            listOf(LevelError.OVERLAP),
            errors(Board(4, 4, listOf(dart(1, 3, 0), dart(2, 3, 0, Dir.DOWN)))),
        )
    }

    @Test
    fun unsolvable() {
        assertEquals(listOf(LevelError.UNSOLVABLE), errors(board(DEADLOCK)))
    }
}
