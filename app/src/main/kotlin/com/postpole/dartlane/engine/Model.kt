package com.postpole.dartlane.engine

/** Direction a dart's head points. The origin is the top-left cell; x grows right, y grows down. */
enum class Dir(val dx: Int, val dy: Int) { UP(0, -1), DOWN(0, 1), LEFT(-1, 0), RIGHT(1, 0) }

data class Cell(val x: Int, val y: Int)

/** A straight bar of [length] (1-3) cells whose head is at [head] and points along [dir]. */
data class Dart(val id: Int, val head: Cell, val dir: Dir, val length: Int) {
    /** The head, then each next cell backwards against [dir]. */
    val cells: List<Cell> = List(length.coerceAtLeast(0)) { i -> Cell(head.x - dir.dx * i, head.y - dir.dy * i) }

    val tail: Cell get() = cells.last()
}

data class Board(val width: Int, val height: Int, val darts: List<Dart>) {
    private val occupancy: Map<Cell, Int> = buildMap {
        for (d in darts) for (c in d.cells) putIfAbsent(c, d.id)
    }

    /** The id of the dart covering [cell], or null. */
    fun occupant(cell: Cell): Int? = occupancy[cell]

    fun inBounds(cell: Cell): Boolean = cell.x in 0 until width && cell.y in 0 until height
}

/** The cells from `head + dir` to the board edge, in travel order. Empty when the head faces the edge. */
fun Board.lane(dart: Dart): List<Cell> {
    val out = ArrayList<Cell>()
    var c = Cell(dart.head.x + dart.dir.dx, dart.head.y + dart.dir.dy)
    while (inBounds(c)) {
        out.add(c)
        c = Cell(c.x + dart.dir.dx, c.y + dart.dir.dy)
    }
    return out
}
