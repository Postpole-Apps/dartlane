package com.postpole.dartlane.engine

enum class LevelError {
    SIZE_OUT_OF_RANGE,
    NO_DARTS,
    DUPLICATE_ID,
    LENGTH_OUT_OF_RANGE,
    OUT_OF_BOUNDS,
    OVERLAP,
    UNSOLVABLE,
}

/** Returns the empty list when [board] is valid. */
fun validate(board: Board): List<LevelError> {
    val errors = LinkedHashSet<LevelError>()
    if (board.width !in 4..10 || board.height !in 4..10) errors.add(LevelError.SIZE_OUT_OF_RANGE)
    if (board.darts.isEmpty()) errors.add(LevelError.NO_DARTS)
    if (board.darts.map { it.id }.toSet().size != board.darts.size) errors.add(LevelError.DUPLICATE_ID)
    if (board.darts.any { it.length !in 1..3 }) errors.add(LevelError.LENGTH_OUT_OF_RANGE)
    if (board.darts.any { d -> d.cells.any { !board.inBounds(it) } }) errors.add(LevelError.OUT_OF_BOUNDS)
    val seen = HashSet<Cell>()
    if (board.darts.any { d -> d.cells.any { !seen.add(it) } }) errors.add(LevelError.OVERLAP)
    if (errors.isEmpty() && !Solver.solve(board).solvable) errors.add(LevelError.UNSOLVABLE)
    return errors.toList()
}
