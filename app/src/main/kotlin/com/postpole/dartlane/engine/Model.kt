package com.postpole.dartlane.engine

/** Travel direction. The origin is the top-left cell; x grows right and y grows down. */
enum class Dir(val dx: Int, val dy: Int) {
    UP(0, -1),
    DOWN(0, 1),
    LEFT(-1, 0),
    RIGHT(1, 0),
}

data class Cell(val x: Int, val y: Int)

/** A straight bar of [length] (1-3) cells whose head points along [dir]. */
data class Dart(val id: Int, val head: Cell, val dir: Dir, val length: Int) {
    /** The head, then each next cell backwards against [dir]. */
    val cells: List<Cell> = List(length.coerceAtLeast(0)) { i ->
        Cell(head.x - dir.dx * i, head.y - dir.dy * i)
    }

    val tail: Cell get() = cells.last()
}

data class Board(val width: Int, val height: Int, val darts: List<Dart>) {
    private val occupants: Map<Cell, Int> = buildMap {
        for (dart in darts) for (cell in dart.cells) put(cell, dart.id)
    }

    /** The id of the dart covering [cell], or null. */
    fun occupant(cell: Cell): Int? = occupants[cell]

    fun inBounds(cell: Cell): Boolean = cell.x in 0 until width && cell.y in 0 until height
}

/** Cells from `head + dir` to the board edge, in travel order. Empty when the head faces its edge. */
fun Board.lane(dart: Dart): List<Cell> {
    val result = ArrayList<Cell>()
    var cell = Cell(dart.head.x + dart.dir.dx, dart.head.y + dart.dir.dy)
    while (inBounds(cell)) {
        result.add(cell)
        cell = Cell(cell.x + dart.dir.dx, cell.y + dart.dir.dy)
    }
    return result
}
