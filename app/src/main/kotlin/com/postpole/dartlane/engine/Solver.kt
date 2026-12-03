package com.postpole.dartlane.engine

data class SolveResult(
    val solvable: Boolean,
    val order: List<Int>,
    val depth: Int,
    val initiallyFree: Int,
    val stuck: Set<Int>,
)

/**
 * Round-based exact solver.
 *
 * Each round removes every remaining dart whose lane holds no remaining dart.
 *
 * Why this is exact: removing a dart never adds a blocker to any lane, so a dart that is free
 * stays free. If the rounds stall, every remaining dart is blocked by another remaining dart,
 * and no tap order can ever remove one.
 *
 * Cost: O(rounds x darts x lane).
 */
object Solver {
    fun solve(board: Board): SolveResult {
        val remaining = LinkedHashMap<Int, Dart>()
        for (d in board.darts.sortedBy { it.id }) remaining[d.id] = d
        val lanes = board.darts.associate { it.id to board.lane(it) }
        val order = ArrayList<Int>()
        var depth = 0
        var initiallyFree = 0
        while (remaining.isNotEmpty()) {
            val free = remaining.values.filter { d ->
                lanes.getValue(d.id).none { c ->
                    val occ = board.occupant(c)
                    occ != null && occ != d.id && occ in remaining
                }
            }
            if (free.isEmpty()) break
            if (depth == 0) initiallyFree = free.size
            for (d in free) {
                order.add(d.id)
                remaining.remove(d.id)
            }
            depth++
        }
        val stuck = remaining.keys.toSet()
        return SolveResult(stuck.isEmpty(), order, depth, initiallyFree, stuck)
    }
}
