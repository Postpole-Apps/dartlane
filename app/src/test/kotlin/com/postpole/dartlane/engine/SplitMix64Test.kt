package com.postpole.dartlane.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitMix64Test {
    @Test
    fun matchesPublishedReferenceVector() {
        // Published SplitMix64 reference output for seed 1234567 (as unsigned 64-bit values).
        val rng = SplitMix64(1234567)
        val expected = listOf(
            "6457827717110365317",
            "3203168211198807973",
            "9817491932198370423",
            "4593380528125082431",
            "16408922859458223821",
        )
        assertEquals(expected, List(5) { rng.nextLong().toULong().toString() })
    }

    @Test
    fun seed42MatchesReference() {
        val rng = SplitMix64(42)
        val expected = listOf(
            "13679457532755275413",
            "2949826092126892291",
            "5139283748462763858",
            "6349198060258255764",
            "701532786141963250",
        )
        assertEquals(expected, List(5) { rng.nextLong().toULong().toString() })
    }

    @Test
    fun nextIntStaysInBound() {
        val rng = SplitMix64(42)
        repeat(10_000) {
            val v = rng.nextInt(7)
            assertTrue(v in 0..6)
        }
    }
}
