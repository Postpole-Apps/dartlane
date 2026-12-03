package com.postpole.dartlane.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DartGeometryTest {
    private val chain = board(CHAIN)

    private fun dart(id: Int) = chain.darts.first { it.id == id }

    @Test fun dart1CellsAndLane() {
        assertEquals(listOf(Cell(1, 0), Cell(0, 0)), dart(1).cells)
        assertEquals(Cell(0, 0), dart(1).tail)
        assertEquals(listOf(Cell(2, 0), Cell(3, 0)), chain.lane(dart(1)))
    }

    @Test fun dart4CellsAndLane() {
        assertEquals(listOf(Cell(1, 2)), dart(4).cells)
        assertEquals(listOf(Cell(1, 1), Cell(1, 0)), chain.lane(dart(4)))
    }

    @Test fun headOnFacingEdgeHasEmptyLane() {
        val b = Board(4, 4, listOf(Dart(1, Cell(3, 0), Dir.RIGHT, 2)))
        assertTrue(b.lane(b.darts[0]).isEmpty())
    }
}
