package com.postpole.dartlane.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** The Expert-track twin of [LevelResult]: same columns, kept in its own table. */
@Entity(tableName = "expert_result")
data class ExpertResult(
    @PrimaryKey val level: Int,
    val firstClearedAt: Long,
    val bestTaps: Int,
    val bestBumps: Int,
    val hintsUsed: Int,
) {
    fun toLevelResult() = LevelResult(level, firstClearedAt, bestTaps, bestBumps, hintsUsed)
}

fun LevelResult.toExpertResult() = ExpertResult(level, firstClearedAt, bestTaps, bestBumps, hintsUsed)
