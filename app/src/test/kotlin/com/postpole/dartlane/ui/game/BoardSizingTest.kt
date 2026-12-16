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

    // --- Landscape phone, tablet, foldable and large font ---------------------------------------

    /** The sizes the game generates: 5 x 5 up to the 6 x 9 of late levels and the Expert track. */
    private val boards = listOf(5 to 5, 5 to 6, 6 to 7, 6 to 8, 6 to 9)

    /**
     * The area the game screen hands to [cellSize] on a [screenW] x [screenH] dp screen: the screen
     * minus the system bars ([barsH]), the top bar (64), the status row (40) and the control bar (80),
     * the latter two growing with [fontScale]; then 16 dp margins each side (width capped at 600) and
     * 12 dp card padding all round.
     */
    private fun area(screenW: Double, screenH: Double, barsH: Double, fontScale: Double = 1.0): Pair<Double, Double> {
        val availW = minOf(screenW - 32, 600.0) - 24
        val availH = screenH - barsH - 64 - 40 * fontScale - 80 * fontScale - 24
        return availW to availH
    }

    /** Fits inside the area, square cells, never below the minimum tap size; scrolls only when it must. */
    private fun assertFitsOrScrolls(name: String, availW: Double, availH: Double) {
        for ((w, h) in boards) {
            val size = cellSize(availW.dp, availH.dp, w, h)
            val cell = size.cell.value.toDouble()
            val msg = "$name ${w}x$h in ${availW}x$availH"
            assertTrue("$msg: cell $cell below the minimum tap size", cell >= 40.0)
            assertTrue("$msg: cell $cell above the cap", cell <= 72.0)
            // One cell side drives both axes, so the cells (and the board's proportions) stay square.
            assertEquals(msg, w.toDouble() / h, (w * cell) / (h * cell), 1e-9)
            assertTrue("$msg: board wider than its area", w * cell <= availW + 0.001)
            if (size.needsScroll) {
                assertEquals(msg, 40.0, cell, 0.0)
                assertTrue("$msg: scrolls although it fits", h * 40.0 > availH || w * 40.0 > availW)
            } else {
                assertTrue("$msg: board taller than its area", h * cell <= availH + 0.001)
            }
        }
    }

    @Test fun landscapePhone_scrollsRatherThanShrinkingBelowTheMinimum() {
        // 800 x 360 dp: only the status bar (24) takes height.
        val (w, h) = area(800.0, 360.0, barsH = 24.0)
        assertFitsOrScrolls("landscape phone", w, h)
        val tall = cellSize(w.dp, h.dp, 6, 9)
        assertTrue(tall.needsScroll)
        assertEquals(40.dp, tall.cell)
    }

    @Test fun tablet600dp_fitsEveryBoardAboveTheMinimum() {
        val (w, h) = area(600.0, 960.0, barsH = 72.0)
        assertFitsOrScrolls("600dp tablet", w, h)
        boards.forEach { (bw, bh) -> assertFalse("$bw x $bh", cellSize(w.dp, h.dp, bw, bh).needsScroll) }
        assertTrue(cellSize(w.dp, h.dp, 6, 9).cell > 40.dp)
    }

    @Test fun tabletLandscape_fitsOrScrollsWithinTheCappedWidth() {
        val (w, h) = area(960.0, 600.0, barsH = 48.0)
        assertEquals(576.0, w, 0.0)
        assertFitsOrScrolls("tablet landscape", w, h)
    }

    @Test fun foldableWithAspect1_5_fitsInEveryPosture() {
        // 600 x 900 dp is a 1.5 aspect unfolded panel.
        val (pw, ph) = area(600.0, 900.0, barsH = 72.0)
        assertFitsOrScrolls("foldable portrait", pw, ph)
        boards.forEach { (bw, bh) -> assertFalse("$bw x $bh", cellSize(pw.dp, ph.dp, bw, bh).needsScroll) }
        val (lw, lh) = area(900.0, 600.0, barsH = 48.0)
        assertFitsOrScrolls("foldable landscape", lw, lh)
        // The same 1.5 aspect on the small cover screen: 360 x 540.
        val (cw, ch) = area(360.0, 540.0, barsH = 72.0)
        assertFitsOrScrolls("foldable cover", cw, ch)
    }

    @Test fun fontScale2_keepsTheMinimumCellAndScrollsWhenItMust() {
        val (w, h) = area(360.0, 640.0, barsH = 72.0, fontScale = 2.0)
        assertFitsOrScrolls("phone at 2.0 font", w, h)
        val tall = cellSize(w.dp, h.dp, 6, 9)
        assertTrue(tall.needsScroll)
        assertEquals(40.dp, tall.cell)
        // A tablet has room for the larger text and still fits the board.
        val (tw, th) = area(600.0, 960.0, barsH = 72.0, fontScale = 2.0)
        assertFitsOrScrolls("tablet at 2.0 font", tw, th)
        assertFalse(cellSize(tw.dp, th.dp, 6, 9).needsScroll)
    }

    @Test fun narrowest320dpPhone_stillFitsTheWidestBoardAtTheMinimum() {
        val (w, _) = area(320.0, 568.0, barsH = 72.0)
        assertTrue(6 * 40.0 <= w)
        assertFalse(cellSize(w.dp, 2_000.dp, 6, 9).needsScroll)
    }
}
