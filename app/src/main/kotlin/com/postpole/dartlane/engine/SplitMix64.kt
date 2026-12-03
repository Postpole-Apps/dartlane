package com.postpole.dartlane.engine

/** Seeded SplitMix64 so generated levels are identical on every device and JVM. */
class SplitMix64(seed: Long) {
    private var state: Long = seed

    fun nextLong(): Long {
        state += 0x9E3779B97F4A7C15uL.toLong()
        var z = state
        z = (z xor (z ushr 30)) * 0xBF58476D1CE4E5B9uL.toLong()
        z = (z xor (z ushr 27)) * 0x94D049BB133111EBuL.toLong()
        return z xor (z ushr 31)
    }

    /** Uniform value in `0 until bound`. */
    fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be positive" }
        return Math.floorMod(nextLong(), bound.toLong()).toInt()
    }

    fun nextBoolean(): Boolean = nextLong() < 0
}
