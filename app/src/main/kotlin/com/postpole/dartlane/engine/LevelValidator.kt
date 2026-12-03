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

object LevelValidator {
    private const val MIN_SIZE = 4
    private const val MAX_SIZE = 10
    private const val MIN_LENGTH = 1
    private const val MAX_LENGTH = 3

    /** Returns an empty list when [board] is valid. */
    fun validate(board: Board): List<LevelError> {
        val errors = LinkedHashSet<LevelError>()
        if (board.width !in MIN_SIZE..MAX_SIZE || board.height !in MIN_SIZE..MAX_SIZE) {
            errors.add(LevelError.SIZE_OUT_OF_RANGE)
        }
        if (board.darts.isEmpty()) errors.add(LevelError.NO_DARTS)
        if (board.darts.map { it.id }.toSet().size != board.darts.size) {
            errors.add(LevelError.DUPLICATE_ID)
        }
        if (board.darts.any { it.length !in MIN_LENGTH..MAX_LENGTH }) {
            errors.add(LevelError.LENGTH_OUT_OF_RANGE)
        }
        val seen = HashSet<Cell>()
        for (dart in board.darts) {
            for (cell in dart.cells) {
                if (!board.inBounds(cell)) errors.add(LevelError.OUT_OF_BOUNDS)
                if (!seen.add(cell)) errors.add(LevelError.OVERLAP)
            }
        }
        if (errors.isEmpty() && !Solver.solve(board).solvable) errors.add(LevelError.UNSOLVABLE)
        return errors.toList()
    }
}
