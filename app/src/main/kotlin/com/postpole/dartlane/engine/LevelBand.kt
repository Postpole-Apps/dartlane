package com.postpole.dartlane.engine

/** Coarse level ranges for analytics, so the raw level number is never logged. */
enum class LevelBand(val code: String) {
    B1_10("1_10"),
    B11_50("11_50"),
    B51_150("51_150"),
    B151_500("151_500"),
    B501_PLUS("501_plus"),
    ;

    companion object {
        fun of(level: Int): LevelBand {
            require(level >= 1) { "level out of range: $level" }
            return when {
                level <= 10 -> B1_10
                level <= 50 -> B11_50
                level <= 150 -> B51_150
                level <= 500 -> B151_500
                else -> B501_PLUS
            }
        }
    }
}
