package com.postpole.dartlane.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class ThemeContrastTest {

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

    private fun check(name: String, fg: Color, bg: Color, min: Double) {
        val r = ratio(fg, bg)
        assertTrue("$name contrast was $r, need >= $min", r >= min)
    }

    private fun text(label: String, s: ColorScheme) {
        check("$label onSurface/surface", s.onSurface, s.surface, 4.5)
        check("$label onSurfaceVariant/surface", s.onSurfaceVariant, s.surface, 4.5)
        check("$label onSurfaceVariant/surfaceContainerHigh", s.onSurfaceVariant, s.surfaceContainerHigh, 4.5)
        check("$label onPrimary/primary", s.onPrimary, s.primary, 4.5)
        check("$label onPrimaryContainer/primaryContainer", s.onPrimaryContainer, s.primaryContainer, 4.5)
        check("$label onSecondaryContainer/secondaryContainer", s.onSecondaryContainer, s.secondaryContainer, 4.5)
        check("$label onTertiaryContainer/tertiaryContainer", s.onTertiaryContainer, s.tertiaryContainer, 4.5)
        check("$label inverseOnSurface/inverseSurface", s.inverseOnSurface, s.inverseSurface, 4.5)
        check("$label outline/surface", s.outline, s.surface, 3.0)
    }

    private fun board(label: String, b: BoardColors) {
        check("$label gridDot/boardBackground", b.gridDot, b.boardBackground, 3.0)
        check("$label dart/boardBackground", b.dart, b.boardBackground, 3.0)
        check("$label dartHint/boardBackground", b.dartHint, b.boardBackground, 3.0)
    }

    /** The intro tip card (secondaryContainer) and the hint outline (tertiary on the board). */
    private fun hintAndTip(label: String, s: ColorScheme, b: BoardColors) {
        check("$label tip onSecondaryContainer/secondaryContainer", s.onSecondaryContainer, s.secondaryContainer, 4.5)
        check("$label hint outline tertiary/boardBackground", s.tertiary, b.boardBackground, 3.0)
    }

    @Test fun lightScheme() = text("light", SlateLaneLight)

    @Test fun darkScheme() = text("dark", SlateLaneDark)

    @Test fun lightHintAndTip() = hintAndTip("light", SlateLaneLight, BoardColorsLight)

    @Test fun darkHintAndTip() = hintAndTip("dark", SlateLaneDark, BoardColorsDark)

    @Test fun lightBoard() = board("light", BoardColorsLight)

    @Test fun darkBoard() = board("dark", BoardColorsDark)
}
