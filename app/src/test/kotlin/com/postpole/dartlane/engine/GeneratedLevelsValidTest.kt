package com.postpole.dartlane.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeneratedLevelsValidTest {
    private val levels = (1..500).toList() + listOf(1_000, 5_000, 9_999)

    private fun band(n: Int): Int = when {
        n <= 3 -> 0
        n <= 15 -> 1
        n <= 40 -> 2
        n <= 80 -> 3
        n <= 150 -> 4
        else -> 5
    }

    @Test fun everyLevelIsValidAndMeetsCurve() {
        val generator = LevelGenerator()
        val total = HashMap<Int, Int>()
        val deepEnough = HashMap<Int, Int>()
        for (n in levels) {
            val board = generator.generate(n)
            assertEquals("level $n", emptyList<LevelError>(), LevelValidator.validate(board))
            assertTrue("level $n width", board.width <= 6)
            if (n <= 3) continue
            val spec = LevelSpec.forLevel(n)
            assertEquals("level $n width", spec.width, board.width)
            assertEquals("level $n height", spec.height, board.height)
            val b = band(n)
            total[b] = (total[b] ?: 0) + 1
            if (Solver.solve(board).depth >= spec.minDepth) deepEnough[b] = (deepEnough[b] ?: 0) + 1
        }
        val shares = total.toSortedMap().map { (b, count) -> b to (deepEnough[b] ?: 0).toDouble() / count }
        val report = shares.joinToString { (b, share) -> "band $b: $share" }
        assertTrue("share of levels with depth >= minDepth must be >= 0.90 per band; $report", shares.all { it.second >= 0.90 })
    }
}
