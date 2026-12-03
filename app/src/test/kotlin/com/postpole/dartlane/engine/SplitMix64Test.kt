package com.postpole.dartlane.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitMix64Test {
    @Test fun seedZeroMatchesPublishedReference() {
        val r = SplitMix64(0)
        assertEquals(0xE220A8397B1DCDAFuL.toLong(), r.nextLong())
        assertEquals(0x6E789E6AA1B965F4uL.toLong(), r.nextLong())
    }

    @Test fun seed42() {
        val r = SplitMix64(42)
        val expected = listOf(
            -4767286540954276203L,
            2949826092126892291L,
            5139283748462763858L,
            6349198060258255764L,
            701532786141963250L,
        )
        assertEquals(expected, List(5) { r.nextLong() })
    }

    @Test fun nextIntInRange() {
        val r = SplitMix64(1)
        repeat(1000) { assertTrue(r.nextInt(7) in 0..6) }
    }
}
