package com.postpole.dartlane.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LevelBandTest {
    @Test fun boundariesMapToTheRightBand() {
        val expected = mapOf(
            1 to "1_10", 10 to "1_10",
            11 to "11_50", 50 to "11_50",
            51 to "51_150", 150 to "51_150",
            151 to "151_500", 500 to "151_500",
            501 to "501_plus", 9_999 to "501_plus",
        )
        expected.forEach { (level, code) -> assertEquals("level $level", code, LevelBand.of(level).code) }
    }

    @Test fun levelBelowOneIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { LevelBand.of(0) }
    }
}
