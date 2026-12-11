package com.postpole.dartlane.engine

/**
 * Picks the dart a hint points at. Always a dart whose lane is clear right now, so following hints
 * can never bump (a free dart stays free, so clearing one can't make the board unsolvable).
 */
object HintPicker {
    /** The id of the hinted dart, or null when the state is complete. */
    fun pick(state: GameState): Int? {
        if (state.isComplete) return null
        var bestId: Int? = null
        var bestCount = -1
        for (dart in state.board.darts.sortedBy { it.id }) {
            if (dart.id !in state.remaining || !isFree(state, dart)) continue
            val after = state.copy(remaining = state.remaining - dart.id)
            val unblocked = state.remaining.count { other ->
                other != dart.id && !isFree(state, dart(state, other)) && isFree(after, dart(state, other))
            }
            if (unblocked > bestCount) {
                bestCount = unblocked
                bestId = dart.id
            }
        }
        return bestId
    }

    private fun dart(state: GameState, id: Int): Dart = state.board.darts.first { it.id == id }

    private fun isFree(state: GameState, dart: Dart): Boolean = state.board.lane(dart).none { cell ->
        val blocker = state.board.occupant(cell)
        blocker != null && blocker != dart.id && blocker in state.remaining
    }
}
