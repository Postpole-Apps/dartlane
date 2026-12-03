package com.postpole.dartlane.engine

enum class DecodeError { BAD_VERSION, BAD_SIZE, BAD_DART, EMPTY }

sealed interface DecodeResult {
    data class Ok(val board: Board) : DecodeResult
    data class Error(val reason: DecodeError) : DecodeResult
}

/** Compact text format: `v1;<W>x<H>;id,headX,headY,DIR,length|...`. Decoding does not validate. */
object BoardCode {
    private const val VERSION = "v1"

    // Lengths outside 1-3 still decode (the validator reports them) but are capped to keep decoding cheap.
    private const val MAX_DECODE_LEN = 1000

    fun encode(board: Board): String {
        val darts = board.darts.sortedBy { it.id }.joinToString("|") { d ->
            "${d.id},${d.head.x},${d.head.y},${dirChar(d.dir)},${d.length}"
        }
        return "$VERSION;${board.width}x${board.height};$darts"
    }

    fun decode(text: String): DecodeResult {
        val t = text.trim()
        if (t.isEmpty()) return DecodeResult.Error(DecodeError.EMPTY)
        val parts = t.split(';')
        if (parts[0] != VERSION) return DecodeResult.Error(DecodeError.BAD_VERSION)
        if (parts.size != 3) return DecodeResult.Error(DecodeError.BAD_DART)
        val size = parts[1].split('x')
        val w = size.getOrNull(0)?.toIntOrNull()
        val h = size.getOrNull(1)?.toIntOrNull()
        if (size.size != 2 || w == null || h == null) return DecodeResult.Error(DecodeError.BAD_SIZE)
        val darts = ArrayList<Dart>()
        for (token in parts[2].split('|')) {
            val f = token.split(',')
            if (f.size != 5) return DecodeResult.Error(DecodeError.BAD_DART)
            val id = f[0].toIntOrNull()
            val x = f[1].toIntOrNull()
            val y = f[2].toIntOrNull()
            val dir = when (f[3]) {
                "U" -> Dir.UP
                "D" -> Dir.DOWN
                "L" -> Dir.LEFT
                "R" -> Dir.RIGHT
                else -> null
            }
            val len = f[4].toIntOrNull()
            if (id == null || x == null || y == null || dir == null || len == null || len !in 0..MAX_DECODE_LEN) {
                return DecodeResult.Error(DecodeError.BAD_DART)
            }
            darts.add(Dart(id, Cell(x, y), dir, len))
        }
        return DecodeResult.Ok(Board(w, h, darts))
    }

    private fun dirChar(d: Dir): Char = when (d) {
        Dir.UP -> 'U'
        Dir.DOWN -> 'D'
        Dir.LEFT -> 'L'
        Dir.RIGHT -> 'R'
    }
}
