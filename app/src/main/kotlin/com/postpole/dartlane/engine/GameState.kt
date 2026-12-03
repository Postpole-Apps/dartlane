package com.postpole.dartlane.engine

data class GameState(
    val board: Board,
    val remaining: Set<Int>,
    val exitOrder: List<Int>,
    val taps: Int,
    val bumps: Int,
    val undos: Int,
) {
    val isComplete: Boolean get() = remaining.isEmpty()

    companion object {
        fun start(board: Board): GameState =
            GameState(board, board.darts.map { it.id }.toSet(), emptyList(), 0, 0, 0)
    }
}

sealed interface TapOutcome {
    /** [travel] = lane size + length: the cells moved until the dart is fully off the board. */
    data class Exit(val dartId: Int, val travel: Int) : TapOutcome

    /** [gap] = empty lane cells before the blocker (0 when adjacent). */
    data class Bump(val dartId: Int, val blockerId: Int, val gap: Int) : TapOutcome

    data object Ignored : TapOutcome
}
