package com.postpole.dartlane.engine

data class GameState(
    val board: Board,
    val remaining: Set<Int>,
    val exitOrder: List<Int>,
    val taps: Int,
    val bumps: Int,
    val undos: Int,
    /** Hints used on this level. A record, not a score. */
    val hints: Int = 0,
) {
    val isComplete: Boolean get() = remaining.isEmpty()

    companion object {
        fun start(board: Board): GameState = GameState(
            board = board,
            remaining = board.darts.map { it.id }.toSet(),
            exitOrder = emptyList(),
            taps = 0,
            bumps = 0,
            undos = 0,
        )
    }
}

sealed interface TapOutcome {
    /** [travel] = lane size + length: cells moved until fully off the board. */
    data class Exit(val dartId: Int, val travel: Int) : TapOutcome

    /** [gap] = empty lane cells before the blocker (0 when adjacent). */
    data class Bump(val dartId: Int, val blockerId: Int, val gap: Int) : TapOutcome

    data object Ignored : TapOutcome
}
