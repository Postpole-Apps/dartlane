package com.postpole.dartlane.ui.game

import androidx.compose.ui.geometry.Offset
import com.postpole.dartlane.engine.Board
import com.postpole.dartlane.engine.Cell
import com.postpole.dartlane.engine.Dart
import com.postpole.dartlane.engine.Dir
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HitTestTest {
    private val cell = 40f
    private val slack = 4f

    // Dart 1: one cell at column 1, row 1. Dart 2: one cell at column 3, row 1 (one empty cell between).
    private val board = Board(
        width = 6,
        height = 6,
        darts = listOf(
            Dart(1, Cell(1, 1), Dir.UP, 1),
            Dart(2, Cell(3, 1), Dir.UP, 1),
        ),
    )

    private fun hit(x: Float, y: Float) = resolveTap(board, cell, Offset(x, y), slack)

    @Test fun centreOfACell_hitsItsDart() {
        assertEquals(1, hit(1.5f * cell, 1.5f * cell))
        assertEquals(2, hit(3.5f * cell, 1.5f * cell))
    }

    @Test fun threeOutsideAOneCellDart_stillHitsIt() {
        assertEquals(1, hit(1f * cell - 3f, 1.5f * cell))
        assertEquals(1, hit(2f * cell + 3f, 1.5f * cell))
        assertEquals(1, hit(1.5f * cell, 1f * cell - 3f))
    }

    @Test fun justPastTheSlack_missesAndSlackIsFourPx() {
        assertNull(hit(1f * cell - 5f, 1.5f * cell))
        assertEquals(1, hit(1f * cell - 4f, 1.5f * cell))
    }

    @Test fun betweenTwoDarts_theNearerWins() {
        // Dart 1's area ends at x = 80 and dart 2's starts at x = 120 (before slack); a 40 px slack
        // makes them overlap between x = 80 and x = 120, with the midpoint at x = 100.
        val wide = 40f
        val nearOne = resolveTap(board, cell, Offset(2.4f * cell, 1.5f * cell), wide)
        val nearTwo = resolveTap(board, cell, Offset(2.6f * cell, 1.5f * cell), wide)
        assertEquals(1, nearOne)
        assertEquals(2, nearTwo)
    }

    @Test fun anEmptyAreaFarFromDarts_hitsNothing() {
        assertNull(hit(5.5f * cell, 5.5f * cell))
        assertNull(hit(0.5f * cell, 4.5f * cell))
    }

    @Test fun onlyRemainingDartsCount() {
        val result = resolveTap(board, cell, Offset(1.5f * cell, 1.5f * cell), slack, remaining = setOf(2))
        assertNull(result)
    }
}
