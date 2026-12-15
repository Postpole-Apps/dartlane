package com.postpole.dartlane.engine

/** Generation parameters for one level. [fill] is the share of cells covered by darts. */
data class LevelSpec(val width: Int, val height: Int, val fill: Double, val minDepth: Int) {
    companion object {
        /** The Expert track: every board is 6 x 9, 70% filled, with a solve depth of at least 10. */
        fun expert(n: Int): LevelSpec {
            require(n in 1..MAX_LEVEL) { "expert level out of range: $n" }
            return LevelSpec(6, 9, 0.70, 10)
        }

        fun forLevel(n: Int): LevelSpec {
            require(n >= 4) { "level $n has no spec; levels 1-3 are hand-made" }
            return when {
                n <= 15 -> LevelSpec(5, 5, 0.45, 2)
                n <= 40 -> LevelSpec(5, 6, 0.50, 3)
                n <= 80 -> LevelSpec(6, 7, 0.55, 4)
                n <= 150 -> LevelSpec(6, 8, 0.60, 4)
                else -> LevelSpec(
                    6,
                    9,
                    minOf(0.70, 0.60 + 0.0005 * (n - 150)),
                    minOf(6, 4 + (n - 150) / 50),
                )
            }
        }
    }
}
