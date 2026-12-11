package com.postpole.dartlane.ui.game

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardSizingTest {
    @Test fun phone360x640_fitsASixByNineBoardAtTheMinimumCell() {
        // 360 x 640 minus bars (24 + 48), top bar 64, status 40, controls 80, margins 32, card padding 24.
        val size = cellSize(304.dp, 360.dp, 6, 9)
        assertEquals(40.dp, size.cell)
        assertFalse(size.needsScroll)
    }

    @Test fun shorterThanTheThreshold_scrollsAtTheMinimumCell() {
        val tight = cellSize(304.dp, 340.dp, 6, 9)
        assertEquals(40.dp, tight.cell)
        assertTrue(tight.needsScroll)
        assertFalse(cellSize(304.dp, 359.99.dp, 6, 9).cell < 40.dp)
        assertTrue(cellSize(304.dp, 359.99.dp, 6, 9).needsScroll)
    }

    @Test fun largeArea_capsTheCellAt72() {
        val size = cellSize(576.dp, 900.dp, 6, 9)
        assertEquals(72.dp, size.cell)
        assertFalse(size.needsScroll)
    }

    @Test fun cellFollowsTheTighterAxis() {
        assertEquals(50.dp, cellSize(300.dp, 900.dp, 6, 9).cell)
        assertEquals(60.dp, cellSize(900.dp, 540.dp, 6, 9).cell)
    }
}
