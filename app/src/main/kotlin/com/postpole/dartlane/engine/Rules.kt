package com.postpole.dartlane.engine

object Rules {
    fun tap(state: GameState, dartId: Int): Pair<GameState, TapOutcome> {
        if (state.isComplete || dartId !in state.remaining) return state to TapOutcome.Ignored
        val dart = state.board.darts.firstOrNull { it.id == dartId }
            ?: return state to TapOutcome.Ignored
        val lane = state.board.lane(dart)
        for ((index, cell) in lane.withIndex()) {
            val blocker = state.board.occupant(cell)
            if (blocker != null && blocker != dartId && blocker in state.remaining) {
                val next = state.copy(taps = state.taps + 1, bumps = state.bumps + 1)
                return next to TapOutcome.Bump(dartId, blocker, index)
            }
        }
        val next = state.copy(
            remaining = state.remaining - dartId,
            exitOrder = state.exitOrder + dartId,
            taps = state.taps + 1,
        )
        return next to TapOutcome.Exit(dartId, lane.size + dart.length)
    }

    /** Re-adds the last exited dart. Taps and bumps are a record, not a score, so they stay. */
    fun undo(state: GameState): GameState? {
        val last = state.exitOrder.lastOrNull() ?: return null
        return state.copy(
            remaining = state.remaining + last,
            exitOrder = state.exitOrder.dropLast(1),
            undos = state.undos + 1,
        )
    }

    /** Only counts the hint; the board is untouched. */
    fun withHint(state: GameState): GameState = state.copy(hints = state.hints + 1)

    /** Puts every dart back. Hints already used stay counted. */
    fun restart(state: GameState): GameState = GameState.start(state.board).copy(hints = state.hints)
}
