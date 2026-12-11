package com.postpole.dartlane.ui.game

import androidx.compose.ui.graphics.Path
import com.postpole.dartlane.engine.Dir

/** Rotation that turns a shape drawn pointing right to point along [this]. */
val Dir.degrees: Float
    get() = when (this) {
        Dir.RIGHT -> 0f
        Dir.DOWN -> 90f
        Dir.LEFT -> 180f
        Dir.UP -> 270f
    }

/**
 * A dart of [length] cells as one path for a cell of [c] px. It is drawn pointing right with its
 * origin at the head-cell centre, so rotate by [Dir.degrees] about the origin and translate to the
 * head centre.
 *
 * Body: 0.36 c thick, from 0.30 c behind the tail-cell centre to the head centre. Head: a triangle
 * 0.56 c wide at its base (on the head centre) and 0.42 c long. Tail: a V notch 0.14 c deep.
 */
fun dartPath(length: Int, c: Float): Path {
    val half = 0.18f * c
    val round = 0.08f * c
    val notchHalf = half - round
    val notchDepth = 0.14f * c
    val back = -((length - 1) * c + 0.30f * c)
    val headHalf = 0.28f * c
    val headLength = 0.42f * c
    return Path().apply {
        moveTo(back + round, -half)
        lineTo(0f, -half)
        lineTo(0f, -headHalf)
        lineTo(headLength, 0f)
        lineTo(0f, headHalf)
        lineTo(0f, half)
        lineTo(back + round, half)
        quadraticTo(back, half, back, notchHalf)
        lineTo(back + notchDepth, 0f)
        lineTo(back, -notchHalf)
        quadraticTo(back, -half, back + round, -half)
        close()
    }
}
