package com.postpole.dartlane.ui.game

import org.junit.Assert.assertEquals
import org.junit.Test

class AnimationTimingTest {
    @Test fun exitDuration_isClamped() {
        assertEquals(160L, exitDurationMs(2))
        assertEquals(165L, exitDurationMs(3)) // just above the floor
        assertEquals(275L, exitDurationMs(5))
        assertEquals(450L, exitDurationMs(12))
        assertEquals(440L, exitDurationMs(8))
        assertEquals(450L, exitDurationMs(9))
    }

    @Test fun bumpDuration_isClamped() {
        assertEquals(110L, bumpDurationMs(0))
        assertEquals(158L, bumpDurationMs(2))
        assertEquals(300L, bumpDurationMs(6))
        assertEquals(300L, bumpDurationMs(5)) // 367.5 clamps down
        assertEquals(110L, bumpDurationMs(1)) // 87.5 clamps up
    }
}
