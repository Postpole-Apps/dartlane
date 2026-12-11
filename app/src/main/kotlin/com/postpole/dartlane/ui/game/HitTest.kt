package com.postpole.dartlane.ui.game

import androidx.compose.ui.geometry.Offset
import com.postpole.dartlane.engine.Board

/**
 * The dart a touch at [offset] (relative to the grid's top-left) hits, or null. Each dart's area is
 * its cells' bounds expanded by [slackPx] on every side; where areas overlap, the dart with the
 * nearest cell centre wins (the lower id on an exact tie). Only darts in [remaining] count when given.
 */
fun resolveTap(
    board: Board,
    cellPx: Float,
    offset: Offset,
    slackPx: Float = 4f,
    remaining: Set<Int>? = null,
): Int? {
    var best: Int? = null
    var bestDistance = Float.MAX_VALUE
    for (dart in board.darts) {
        if (remaining != null && dart.id !in remaining) continue
        val left = dart.cells.minOf { it.x } * cellPx - slackPx
        val right = (dart.cells.maxOf { it.x } + 1) * cellPx + slackPx
        val top = dart.cells.minOf { it.y } * cellPx - slackPx
        val bottom = (dart.cells.maxOf { it.y } + 1) * cellPx + slackPx
        if (offset.x < left || offset.x > right || offset.y < top || offset.y > bottom) continue
        val distance = dart.cells.minOf { cell ->
            val dx = (cell.x + 0.5f) * cellPx - offset.x
            val dy = (cell.y + 0.5f) * cellPx - offset.y
            dx * dx + dy * dy
        }
        if (distance < bestDistance || (distance == bestDistance && dart.id < (best ?: Int.MAX_VALUE))) {
            best = dart.id
            bestDistance = distance
        }
    }
    return best
}
