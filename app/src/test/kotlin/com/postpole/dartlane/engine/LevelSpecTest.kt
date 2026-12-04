package com.postpole.dartlane.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class LevelSpecTest {
    private fun check(n: Int, w: Int, h: Int, fill: Double, depth: Int) {
        assertEquals("level $n", LevelSpec(w, h, fill, depth), LevelSpec.forLevel(n))
    }

    @Test fun boundaries() {
        check(4, 5, 5, 0.45, 2)
        check(15, 5, 5, 0.45, 2)
        check(16, 5, 6, 0.50, 3)
        check(40, 5, 6, 0.50, 3)
        check(41, 6, 7, 0.55, 4)
        check(80, 6, 7, 0.55, 4)
        check(81, 6, 8, 0.60, 4)
        check(150, 6, 8, 0.60, 4)
        check(151, 6, 9, 0.60 + 0.0005, 4)
        check(200, 6, 9, 0.60 + 0.0005 * 50, 5)
        check(250, 6, 9, 0.60 + 0.0005 * 100, 6)
    }

    @Test fun capsAtHighLevels() {
        check(650, 6, 9, 0.70, 6)
        check(9_999, 6, 9, 0.70, 6)
    }
}
