package com.postpole.dartlane.engine

/** Standard SplitMix64, so seeded levels are identical on every device and JVM. */
class SplitMix64(seed: Long) {
    private var state = seed

    fun nextLong(): Long {
        state += GAMMA
        var z = state
        z = (z xor (z ushr 30)) * MUL1
        z = (z xor (z ushr 27)) * MUL2
        return z xor (z ushr 31)
    }

    /** Uniform in `0 until bound`, using rejection sampling to avoid modulo bias. */
    fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be positive" }
        val b = bound.toLong()
        val limit = Long.MAX_VALUE - (Long.MAX_VALUE % b)
        while (true) {
            val r = nextLong() ushr 1
            if (r < limit) return (r % b).toInt()
        }
    }

    fun nextBoolean(): Boolean = nextLong() < 0

    private companion object {
        val GAMMA = 0x9E3779B97F4A7C15uL.toLong()
        val MUL1 = 0xBF58476D1CE4E5B9uL.toLong()
        val MUL2 = 0x94D049BB133111EBuL.toLong()
    }
}
