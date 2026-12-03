package com.postpole.dartlane.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SolverExhaustiveTest {
    private fun randomBoard(seed: Long): Board {
        val rng = SplitMix64(seed)
        val w = 4 + rng.nextInt(2)
        val h = 4 + rng.nextInt(2)
        val target = 1 + rng.nextInt(6)
        val used = HashSet<Cell>()
        val darts = ArrayList<Dart>()
        var attempts = 0
        while (darts.size < target && attempts < 100) {
            attempts++
            val dir = Dir.entries[rng.nextInt(4)]
            val dart = Dart(
                darts.size + 1,
                Cell(rng.nextInt(w), rng.nextInt(h)),
                dir,
                1 + rng.nextInt(3),
            )
            val board = Board(w, h, emptyList())
            if (dart.cells.all { board.inBounds(it) && it !in used }) {
                used.addAll(dart.cells)
                darts.add(dart)
            }
        }
        return Board(w, h, darts)
    }

    /** Tries every tap order (bumps change nothing, so only exit sequences matter). */
    private fun bruteForceSolvable(state: GameState): Boolean {
        if (state.isComplete) return true
        for (id in state.remaining) {
            val (next, outcome) = Rules.tap(state, id)
            if (outcome is TapOutcome.Exit && bruteForceSolvable(next)) return true
        }
        return false
    }

    @Test
    fun solverAgreesWithBruteForce() {
        var solvable = 0
        var unsolvable = 0
        for (seed in 1L..300L) {
            val board = randomBoard(seed)
            val result = Solver.solve(board)
            val start = GameState.start(board)
            if (result.solvable) {
                solvable++
                var s = start
                for (id in result.order) {
                    val (next, outcome) = Rules.tap(s, id)
                    if (outcome !is TapOutcome.Exit) fail("seed $seed: tap $id gave $outcome")
                    s = next
                }
                assertTrue("seed $seed", s.isComplete)
                assertEquals("seed $seed", 0, s.bumps)
            } else {
                unsolvable++
                assertTrue("seed $seed: brute force solved it", !bruteForceSolvable(start))
            }
        }
        assertTrue("need both kinds of board", solvable > 0 && unsolvable > 0)
    }
}
