package com.postpole.dartlane.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SolverExhaustiveTest {
    private fun randomBoard(seed: Long): Board {
        val rng = SplitMix64(seed)
        val w = 4 + rng.nextInt(2)
        val h = 4 + rng.nextInt(2)
        val count = 1 + rng.nextInt(6)
        val used = HashSet<Cell>()
        val darts = ArrayList<Dart>()
        var attempts = 0
        while (darts.size < count && attempts++ < 200) {
            val head = Cell(rng.nextInt(w), rng.nextInt(h))
            val dir = Dir.entries[rng.nextInt(4)]
            val dart = Dart(darts.size + 1, head, dir, 1 + rng.nextInt(3))
            val fits = dart.cells.all { it.x in 0 until w && it.y in 0 until h && it !in used }
            if (fits) {
                used.addAll(dart.cells)
                darts.add(dart)
            }
        }
        return Board(w, h, darts)
    }

    /** Brute force over every tap order: true if some sequence of exits clears the board. */
    private fun canComplete(state: GameState): Boolean {
        if (state.isComplete) return true
        for (id in state.remaining) {
            val (next, outcome) = Rules.tap(state, id)
            if (outcome is TapOutcome.Exit && canComplete(next)) return true
        }
        return false
    }

    @Test fun solverAgreesWithBruteForce() {
        var solvable = 0
        var unsolvable = 0
        for (seed in 1L..300L) {
            val b = randomBoard(seed)
            assertTrue("seed $seed", validate(b).all { it == LevelError.UNSOLVABLE })
            val r = Solver.solve(b)
            if (r.solvable) {
                solvable++
                var s = GameState.start(b)
                for (id in r.order) s = Rules.tap(s, id).first
                assertTrue("seed $seed", s.isComplete)
                assertEquals("seed $seed", 0, s.bumps)
            } else {
                unsolvable++
                assertFalse("seed $seed", canComplete(GameState.start(b)))
            }
        }
        assertTrue("need both kinds: $solvable/$unsolvable", solvable > 0 && unsolvable > 0)
    }
}
