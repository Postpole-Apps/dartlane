package com.postpole.dartlane.engine

data class SolveResult(
    val solvable: Boolean,
    val order: List<Int>,
    val depth: Int,
    val initiallyFree: Int,
    val stuck: Set<Int>,
)

/**
 * Round-based solver.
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
        val lanes = board.darts.associate { it.id to board.lane(it) }
        val remaining = board.darts.map { it.id }.toMutableSet()
        val order = ArrayList<Int>()
        var depth = 0
        var initiallyFree = 0
        while (remaining.isNotEmpty()) {
            val free = remaining.filter { id ->
                lanes.getValue(id).none { cell ->
                    val o = board.occupant(cell)
                    o != null && o != id && o in remaining
                }
            }.sorted()
            if (free.isEmpty()) break
            if (depth == 0) initiallyFree = free.size
            order.addAll(free)
            remaining.removeAll(free.toSet())
            depth++
        }
        return SolveResult(
            solvable = remaining.isEmpty(),
            order = order,
            depth = depth,
            initiallyFree = initiallyFree,
            stuck = remaining.toSet(),
        )
    }
}
