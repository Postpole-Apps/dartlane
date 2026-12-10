package com.postpole.dartlane.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** The first clear of a level, plus the best run so far (fewest bumps, then fewest taps). */
@Entity(tableName = "level_result")
data class LevelResult(
    @PrimaryKey val level: Int,
    val firstClearedAt: Long,
    val bestTaps: Int,
    val bestBumps: Int,
    val hintsUsed: Int,
) {
    /** True when this run beats [other]: fewer bumps, or equal bumps and fewer taps. */
    fun isBetterRunThan(other: LevelResult): Boolean =
        bestBumps < other.bestBumps || (bestBumps == other.bestBumps && bestTaps < other.bestTaps)

    /** Keeps the better run's numbers and the earlier [firstClearedAt]. */
    fun mergedWith(other: LevelResult): LevelResult {
        val best = if (other.isBetterRunThan(this)) other else this
        return best.copy(firstClearedAt = minOf(firstClearedAt, other.firstClearedAt))
    }
}
