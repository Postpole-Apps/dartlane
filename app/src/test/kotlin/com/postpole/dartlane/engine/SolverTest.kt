package com.postpole.dartlane.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SolverTest {
    @Test fun chainIsSolvable() {
        val r = Solver.solve(board(CHAIN))
        assertTrue(r.solvable)
        assertEquals(listOf(3, 2, 1, 4), r.order)
        assertEquals(4, r.depth)
        assertEquals(1, r.initiallyFree)
        assertTrue(r.stuck.isEmpty())
    }

    @Test fun deadlockIsNotSolvable() {
        val r = Solver.solve(board(DEADLOCK))
        assertFalse(r.solvable)
        assertEquals(setOf(1, 2, 3, 4), r.stuck)
        assertEquals(0, r.initiallyFree)
    }

    @Test fun singleDartHasDepthOne() {
        val r = Solver.solve(Board(4, 4, listOf(Dart(1, Cell(1, 1), Dir.RIGHT, 1))))
        assertEquals(1, r.depth)
        assertTrue(r.solvable)
    }

    @Test fun tenByTenWithFortyDartsIsFast() {
        // Four length-2 darts per row on 10 rows, alternating directions: 40 darts.
        val darts = ArrayList<Dart>()
        var id = 1
        for (y in 0 until 10) {
            for (k in 0 until 4) {
                val dir = if (k % 2 == 0) Dir.LEFT else Dir.RIGHT
                val head = if (dir == Dir.RIGHT) Cell(k * 2 + 1, y) else Cell(k * 2, y)
                darts.add(Dart(id++, head, dir, 2))
            }
        }
        val b = Board(10, 10, darts)
        assertEquals(40, b.darts.size)
        Solver.solve(b) // warm up
        val start = System.nanoTime()
        val r = Solver.solve(b)
        val ms = (System.nanoTime() - start) / 1_000_000.0
        assertTrue(r.depth >= 1)
        assertTrue("took $ms ms", ms < 50)
    }
}
