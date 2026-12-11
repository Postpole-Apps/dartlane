package com.postpole.dartlane.engine

/** Chooses the dart a hint points at. Pure: the same state always gives the same answer. */
object HintPicker {
    /**
     * The id of a dart that is free to leave now, or null when the state is complete. Among the free
     * darts it prefers the one whose removal frees the most others; a tie goes to the lowest id.
     * A free dart stays free, so clearing it can never make a solvable board unsolvable.
     */
    fun pick(state: GameState): Int? {
        if (state.isComplete) return null
        val remaining = state.remaining
        val darts = state.board.darts.filter { it.id in remaining }
        val free = darts.filter { isFree(state.board, it, remaining) }
        if (free.isEmpty()) return null
        val freeIds = free.map { it.id }.toSet()
        return free
            .map { dart ->
                val after = remaining - dart.id
                val unlocked = darts.count { other ->
                    other.id != dart.id && other.id !in freeIds && isFree(state.board, other, after)
                }
                dart.id to unlocked
            }
            .sortedWith(compareByDescending<Pair<Int, Int>> { it.second }.thenBy { it.first })
            .first()
            .first
    }

    private fun isFree(board: Board, dart: Dart, remaining: Set<Int>): Boolean =
        board.lane(dart).none { cell ->
            val blocker = board.occupant(cell)
            blocker != null && blocker != dart.id && blocker in remaining
        }
}
