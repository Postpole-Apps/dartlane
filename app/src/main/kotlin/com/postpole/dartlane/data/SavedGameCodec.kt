package com.postpole.dartlane.data

import com.postpole.dartlane.engine.MAX_LEVEL

/** The fields of the `saved_game` string, before it is replayed against a board. */
data class SavedGameData(
    val level: Int,
    val exitOrder: List<Int>,
    val taps: Int,
    val bumps: Int,
    val undos: Int,
    val hints: Int,
)

/** Format: `level;exitOrder;taps;bumps;undos;hints`, exitOrder = ids joined by `,` (may be empty). */
object SavedGameCodec {
    fun encode(data: SavedGameData): String =
        listOf(data.level, data.exitOrder.joinToString(","), data.taps, data.bumps, data.undos, data.hints)
            .joinToString(";")

    /** Returns null when [raw] is missing or malformed. */
    fun parse(raw: String?): SavedGameData? {
        if (raw == null) return null
        val parts = raw.split(';')
        if (parts.size != 6) return null
        val level = parts[0].toIntOrNull() ?: return null
        if (level !in 1..MAX_LEVEL) return null
        val exitOrder = if (parts[1].isEmpty()) {
            emptyList()
        } else {
            parts[1].split(',').map { it.toIntOrNull()?.takeIf { id -> id >= 0 } ?: return null }
        }
        if (exitOrder.toSet().size != exitOrder.size) return null
        val taps = parts[2].toIntOrNull() ?: return null
        val bumps = parts[3].toIntOrNull() ?: return null
        val undos = parts[4].toIntOrNull() ?: return null
        val hints = parts[5].toIntOrNull() ?: return null
        if (taps < exitOrder.size || bumps < 0 || undos < 0 || hints < 0) return null
        return SavedGameData(level, exitOrder, taps, bumps, undos, hints)
    }
}
