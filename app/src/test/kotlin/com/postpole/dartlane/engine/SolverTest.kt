package com.postpole.dartlane.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SolverTest {
    @Test
    fun chainIsSolvable() {
        val r = Solver.solve(board(CHAIN))
        assertTrue(r.solvable)
        assertEquals(listOf(3, 2, 1, 4), r.order)
        assertEquals(4, r.depth)
        assertEquals(1, r.initiallyFree)
        assertTrue(r.stuck.isEmpty())
    }

    @Test
    fun deadlockIsNotSolvable() {
        val r = Solver.solve(board(DEADLOCK))
        assertFalse(r.solvable)
        assertEquals(setOf(1, 2, 3, 4), r.stuck)
        assertEquals(0, r.initiallyFree)
    }

    @Test
    fun singleDartHasDepthOne() {
        val b = Board(4, 4, listOf(Dart(1, Cell(1, 1), Dir.RIGHT, 2)))
        assertEquals(1, Solver.solve(b).depth)
    }

    @Test
    fun largeBoardSolvesQuickly() {
        // 40 horizontal one-cell darts, 4 per row on 10 rows, all facing RIGHT:
        // each is blocked by the dart to its right, so this is a deep worst-case chain.
        val darts = ArrayList<Dart>()
        var id = 1
        for (y in 0 until 10) for (x in 0 until 4) darts.add(Dart(id++, Cell(x, y), Dir.RIGHT, 1))
        val b = Board(10, 10, darts)
        Solver.solve(b) // warm up the JIT
        val start = System.nanoTime()
        val r = Solver.solve(b)
        val ms = (System.nanoTime() - start) / 1_000_000
        assertTrue(r.solvable)
        assertTrue("took $ms ms", ms < 50)
    }
}
