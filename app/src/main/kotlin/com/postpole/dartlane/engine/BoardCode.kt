package com.postpole.dartlane.engine

enum class DecodeError { BAD_VERSION, BAD_SIZE, BAD_DART, EMPTY }

sealed interface DecodeResult {
    data class Ok(val board: Board) : DecodeResult
    data class Error(val reason: DecodeError) : DecodeResult
}

/** Compact text format: `v1;<W>x<H>;id,headX,headY,DIR,length|...`. Decoding does not validate. */
object BoardCode {
    private const val VERSION = "v1"

    fun encode(board: Board): String {
        val darts = board.darts.sortedBy { it.id }.joinToString("|") { d ->
            "${d.id},${d.head.x},${d.head.y},${dirChar(d.dir)},${d.length}"
        }
        return "$VERSION;${board.width}x${board.height};$darts"
    }

    fun decode(text: String): DecodeResult {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return DecodeResult.Error(DecodeError.EMPTY)
        val parts = trimmed.split(';')
        if (parts[0] != VERSION) return DecodeResult.Error(DecodeError.BAD_VERSION)
        if (parts.size != 3) return DecodeResult.Error(DecodeError.BAD_DART)
        val size = parts[1].split('x')
        if (size.size != 2) return DecodeResult.Error(DecodeError.BAD_SIZE)
        val width = size[0].toIntOrNull()
        val height = size[1].toIntOrNull()
        if (width == null || height == null) return DecodeResult.Error(DecodeError.BAD_SIZE)
        val darts = ArrayList<Dart>()
        for (token in parts[2].split('|')) {
            val f = token.split(',')
            if (f.size != 5) return DecodeResult.Error(DecodeError.BAD_DART)
            val id = f[0].toIntOrNull()
            val x = f[1].toIntOrNull()
            val y = f[2].toIntOrNull()
            val dir = parseDir(f[3])
            val length = f[4].toIntOrNull()
            if (id == null || x == null || y == null || dir == null || length == null) {
                return DecodeResult.Error(DecodeError.BAD_DART)
            }
            // Cap so hostile input cannot allocate huge cell lists; the validator rejects 4+.
            if (length !in 0..MAX_DECODE_LENGTH) return DecodeResult.Error(DecodeError.BAD_DART)
            darts.add(Dart(id, Cell(x, y), dir, length))
        }
        return DecodeResult.Ok(Board(width, height, darts))
    }

    private const val MAX_DECODE_LENGTH = 16

    private fun dirChar(dir: Dir): Char = when (dir) {
        Dir.UP -> 'U'
        Dir.DOWN -> 'D'
        Dir.LEFT -> 'L'
        Dir.RIGHT -> 'R'
    }

    private fun parseDir(s: String): Dir? = when (s) {
        "U" -> Dir.UP
        "D" -> Dir.DOWN
        "L" -> Dir.LEFT
        "R" -> Dir.RIGHT
        else -> null
    }
}
