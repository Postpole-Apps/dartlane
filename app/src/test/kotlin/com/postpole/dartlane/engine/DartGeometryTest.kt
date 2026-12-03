package com.postpole.dartlane.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DartGeometryTest {
    private val chain = board(CHAIN)

    @Test
    fun dart1CellsAndLane() {
        val d = chain.darts.first { it.id == 1 }
        assertEquals(listOf(Cell(1, 0), Cell(0, 0)), d.cells)
        assertEquals(Cell(0, 0), d.tail)
        assertEquals(listOf(Cell(2, 0), Cell(3, 0)), chain.lane(d))
    }

    @Test
    fun dart4CellsAndLane() {
        val d = chain.darts.first { it.id == 4 }
        assertEquals(listOf(Cell(1, 2)), d.cells)
        assertEquals(listOf(Cell(1, 1), Cell(1, 0)), chain.lane(d))
    }

    @Test
    fun headOnFacingEdgeHasEmptyLane() {
        val b = Board(4, 4, listOf(Dart(1, Cell(3, 0), Dir.RIGHT, 2)))
        assertTrue(b.lane(b.darts[0]).isEmpty())
    }
}
