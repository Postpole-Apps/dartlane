package com.postpole.dartlane.engine

object Rules {
    fun tap(state: GameState, dartId: Int): Pair<GameState, TapOutcome> {
        if (state.isComplete || dartId !in state.remaining) return state to TapOutcome.Ignored
        val dart = state.board.darts.firstOrNull { it.id == dartId } ?: return state to TapOutcome.Ignored
        val lane = state.board.lane(dart)
        for ((gap, cell) in lane.withIndex()) {
            val occ = state.board.occupant(cell)
            if (occ != null && occ != dartId && occ in state.remaining) {
                val next = state.copy(taps = state.taps + 1, bumps = state.bumps + 1)
                return next to TapOutcome.Bump(dartId, occ, gap)
            }
        }
        val next = state.copy(
            remaining = state.remaining - dartId,
            exitOrder = state.exitOrder + dartId,
            taps = state.taps + 1,
        )
        return next to TapOutcome.Exit(dartId, lane.size + dart.length)
    }

    /** Returns null when nothing has exited. Taps and bumps are a record, not a score, so they stay. */
    fun undo(state: GameState): GameState? {
        val last = state.exitOrder.lastOrNull() ?: return null
        return state.copy(
            remaining = state.remaining + last,
            exitOrder = state.exitOrder.dropLast(1),
            undos = state.undos + 1,
        )
    }

    fun restart(state: GameState): GameState = GameState.start(state.board)
}
