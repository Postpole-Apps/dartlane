package com.postpole.dartlane.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class BoardThemeContrastTest {
    private fun channel(v: Int): Double {
        val c = v / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(color: Color): Double {
        val argb = color.toArgb()
        return 0.2126 * channel((argb shr 16) and 0xFF) +
            0.7152 * channel((argb shr 8) and 0xFF) +
            0.0722 * channel(argb and 0xFF)
    }

    private fun ratio(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    @Test fun everyThemeAndMode_hasAtLeast3To1OnTheBoard() {
        for (theme in BoardTheme.entries) {
            for (dark in listOf(false, true)) {
                val c = theme.boardColors(dark)
                val mode = if (dark) "dark" else "light"
                val pairs = mapOf("gridDot" to c.gridDot, "dart" to c.dart, "dartHint" to c.dartHint, "dartBump" to c.dartBump)
                for ((name, color) in pairs) {
                    val r = ratio(color, c.boardBackground)
                    assertTrue("$theme $mode $name on boardBackground was $r, need >= 3.0", r >= 3.0)
                }
            }
        }
    }

    @Test fun slateIsTheExistingPalette() {
        assertTrue(BoardTheme.SLATE.boardColors(false) == BoardColorsLight)
        assertTrue(BoardTheme.SLATE.boardColors(true) == BoardColorsDark)
    }

    @Test fun onlySlateIsFree() {
        assertTrue(BoardTheme.entries.filter { !it.isPro } == listOf(BoardTheme.SLATE))
    }
}
