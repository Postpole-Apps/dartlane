package com.postpole.dartlane.ui.game

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.postpole.dartlane.engine.Board
import com.postpole.dartlane.engine.Cell
import com.postpole.dartlane.engine.Dir
import com.postpole.dartlane.ui.theme.BoardColors
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val HINT_OUTLINE_WIDTH = 3.dp
private val HINT_OUTLINE_GAP = 2.dp
private const val HINT_OUTLINE_RADIUS_CELLS = 0.25f
const val HINT_PULSE_MS = 1_200

/**
 * Cosmetic motion for the board. The game state has already changed when these run: an exiting
 * dart is no longer in `remaining`, so it is kept here only until its slide finishes.
 */
@Stable
class BoardAnimator(private val scope: CoroutineScope, private val reducedMotion: Boolean) {
    /** Exiting darts: forward travel in cells, and alpha. */
    val exitOffset = mutableStateMapOf<Int, Animatable<Float, *>>()
    val exitAlpha = mutableStateMapOf<Int, Animatable<Float, *>>()
    val bumpOffset = mutableStateMapOf<Int, Animatable<Float, *>>()
    val shake = mutableStateMapOf<Int, Animatable<Float, *>>()

    /** Whether a blocker's shake runs along x (the bump was vertical) or along y. */
    val shakeAlongX = mutableStateMapOf<Int, Boolean>()
    val fadeIn = mutableStateMapOf<Int, Animatable<Float, *>>()
    val tinted = mutableStateMapOf<Int, Int>()

    private val jobs = HashMap<Int, Job>()
    private var token = 0

    fun isLeaving(id: Int) = id in exitOffset

    fun exit(dartId: Int, travel: Int) {
        if (reducedMotion) return
        jobs.remove(dartId)?.cancel()
        val offset = Animatable(0f)
        val alpha = Animatable(1f)
        exitOffset[dartId] = offset
        exitAlpha[dartId] = alpha
        val duration = exitDurationMs(travel)
        jobs[dartId] = scope.launch {
            launch {
                delay((duration - EXIT_FADE_MS).coerceAtLeast(0))
                alpha.animateTo(0f, tween(minOf(duration, EXIT_FADE_MS.toLong()).toInt()))
            }
            offset.animateTo(travel.toFloat(), tween(duration.toInt(), easing = FastOutLinearInEasing))
            exitOffset.remove(dartId)
            exitAlpha.remove(dartId)
        }
    }

    fun restore(dartId: Int) {
        jobs.remove(dartId)?.cancel()
        exitOffset.remove(dartId)
        exitAlpha.remove(dartId)
        if (reducedMotion) return
        val alpha = Animatable(0f)
        fadeIn[dartId] = alpha
        scope.launch {
            alpha.animateTo(1f, tween(RESTORE_FADE_MS))
            fadeIn.remove(dartId)
        }
    }

    fun bump(dartId: Int, blockerId: Int, gap: Int, dir: Dir, shakePx: Float) {
        tint(dartId)
        tint(blockerId)
        if (reducedMotion) return
        val forward = bumpOffset.getOrPut(dartId) { Animatable(0f) }
        scope.launch {
            forward.animateTo((gap + 0.25f), tween(bumpDurationMs(gap).toInt()))
            forward.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = 900f))
        }
        shakeAlongX[blockerId] = dir == Dir.UP || dir == Dir.DOWN
        val sideways = shake.getOrPut(blockerId) { Animatable(0f) }
        scope.launch {
            sideways.snapTo(0f)
            sideways.animateTo(
                0f,
                keyframes {
                    durationMillis = 120
                    shakePx at 15
                    -shakePx at 45
                    shakePx at 75
                    -shakePx at 105
                    0f at 120
                },
            )
        }
    }

    private fun tint(id: Int) {
        val mine = ++token
        tinted[id] = mine
        scope.launch {
            delay(BUMP_TINT_MS)
            if (tinted[id] == mine) tinted.remove(id)
        }
    }
}

@Composable
fun BoardCanvas(
    board: Board,
    remaining: Set<Int>,
    cellPx: Int,
    colors: BoardColors,
    animator: BoardAnimator,
    modifier: Modifier = Modifier,
    /** The dart a hint points at, drawn in the hint colour with an outline; null for none. */
    hintDartId: Int? = null,
    /** Changes on every hint tap so the pulse plays again. */
    hintTick: Int = 0,
    hintOutline: Color = Color.Unspecified,
    reducedMotion: Boolean = false,
) {
    val c = cellPx.toFloat()
    val paths = remember(cellPx) { (1..3).associateWith { dartPath(it, c) } }
    val occupied = remember(board, remaining) {
        buildSet<Cell> { for (d in board.darts) if (d.id in remaining) addAll(d.cells) }
    }
    val dotRadius = with(LocalDensity.current) { 1.5.dp.toPx() }
    val outlineWidth = with(LocalDensity.current) { HINT_OUTLINE_WIDTH.toPx() }
    val outlineGap = with(LocalDensity.current) { HINT_OUTLINE_GAP.toPx() }
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(hintDartId, hintTick, reducedMotion) {
        pulse.snapTo(1f)
        if (hintDartId != null && !reducedMotion) {
            // 1.00 -> 1.06 -> 1.00, twice, over 1,200 ms.
            pulse.animateTo(
                1f,
                keyframes {
                    durationMillis = HINT_PULSE_MS
                    1.06f at 300
                    1f at 600
                    1.06f at 900
                    1f at HINT_PULSE_MS
                },
            )
        }
    }
    Canvas(modifier.fillMaxSize()) {
        for (y in 0 until board.height) for (x in 0 until board.width) {
            if (Cell(x, y) !in occupied) {
                drawCircle(colors.gridDot, dotRadius, Offset((x + 0.5f) * c, (y + 0.5f) * c))
            }
        }
        for (dart in board.darts) {
            val id = dart.id
            if (id !in remaining && !animator.isLeaving(id)) continue
            val forward = (animator.exitOffset[id]?.value ?: 0f) + (animator.bumpOffset[id]?.value ?: 0f)
            val side = animator.shake[id]?.value ?: 0f
            val alpha = (animator.exitAlpha[id]?.value ?: 1f) * (animator.fadeIn[id]?.value ?: 1f)
            val hinted = id == hintDartId
            val color: Color = when {
                id in animator.tinted -> colors.dartBump
                hinted -> colors.dartHint
                else -> colors.dart
            }
            val alongX = animator.shakeAlongX[id] == true
            val head = Offset(
                (dart.head.x + 0.5f + dart.dir.dx * forward) * c + if (alongX) side else 0f,
                (dart.head.y + 0.5f + dart.dir.dy * forward) * c + if (alongX) 0f else side,
            )
            if (hinted && hintOutline != Color.Unspecified) {
                val inset = outlineGap + outlineWidth / 2
                val left = dart.cells.minOf { it.x } * c - inset
                val top = dart.cells.minOf { it.y } * c - inset
                val right = (dart.cells.maxOf { it.x } + 1) * c + inset
                val bottom = (dart.cells.maxOf { it.y } + 1) * c + inset
                drawRoundRect(
                    color = hintOutline,
                    topLeft = Offset(left, top),
                    size = Size(right - left, bottom - top),
                    cornerRadius = CornerRadius(c * HINT_OUTLINE_RADIUS_CELLS),
                    style = Stroke(outlineWidth),
                )
            }
            withTransform({
                translate(head.x, head.y)
                rotate(dart.dir.degrees, Offset.Zero)
                if (hinted) {
                    // Pulse around the middle of the dart's own cells (the body runs back along -x here).
                    val middle = (dart.length - 1) / 2f
                    scale(pulse.value, pulse.value, Offset(-middle * c, 0f))
                }
            }) {
                drawPath(paths.getValue(dart.length.coerceIn(1, 3)), color, alpha)
            }
        }
    }
}
