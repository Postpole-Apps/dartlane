package com.postpole.dartlane.ui.game

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val MaxCell: Dp = 72.dp
val MinCell: Dp = 40.dp

/** [cell] is the side of one square cell. When [needsScroll] the board is taller than its area. */
data class BoardSize(val cell: Dp, val needsScroll: Boolean)

/**
 * The cell size for a [width] x [height] board in an area of [availW] x [availH] (the area inside
 * the card padding). Capped at [MaxCell]; never below [MinCell], in which case the board scrolls.
 */
fun cellSize(availW: Dp, availH: Dp, width: Int, height: Int): BoardSize {
    val fit = minOf(availW / width, availH / height, MaxCell)
    return BoardSize(cell = maxOf(fit, MinCell), needsScroll = fit < MinCell)
}
