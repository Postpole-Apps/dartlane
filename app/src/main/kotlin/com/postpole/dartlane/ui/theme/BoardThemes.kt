package com.postpole.dartlane.ui.theme

import androidx.compose.ui.graphics.Color

/** Board colour palettes. SLATE is free; the other four are part of Pro. They never change the app chrome. */
enum class BoardTheme(val code: String, val isPro: Boolean) {
    SLATE("slate", false),
    SAND("sand", true),
    MOSS("moss", true),
    INK("ink", true),
    DUSK("dusk", true),
    ;

    companion object {
        /** The theme stored under [name], or SLATE when missing or unknown. */
        fun fromName(name: String?): BoardTheme = entries.firstOrNull { it.name == name } ?: SLATE

        /** The theme actually drawn: a Pro theme without Pro (for example after a refund) shows as SLATE. */
        fun effective(stored: BoardTheme, ownsPro: Boolean): BoardTheme = if (stored.isPro && !ownsPro) SLATE else stored
    }
}

private fun colors(background: Long, dot: Long, dart: Long, hint: Long, bump: Long) = BoardColors(
    boardBackground = Color(background),
    gridDot = Color(dot),
    dart = Color(dart),
    dartHint = Color(hint),
    dartBump = Color(bump),
)

private val SandLight = colors(0xFFF3EDE4, 0xFF7D7464, 0xFF6B4F2A, 0xFF2F6B5E, 0xFFBA1A1A)
private val SandDark = colors(0xFF2A2620, 0xFF9C9384, 0xFFE3C79F, 0xFF8FD3C1, 0xFFFFB4AB)
private val MossLight = colors(0xFFE8EFE6, 0xFF6F7A6C, 0xFF3B6A3E, 0xFF9C432E, 0xFFBA1A1A)
private val MossDark = colors(0xFF1C221B, 0xFF8C978A, 0xFFA5D6A0, 0xFFFFB4A3, 0xFFFFB4AB)
private val InkLight = colors(0xFFECEBF2, 0xFF71707D, 0xFF2B2A3A, 0xFFA23E62, 0xFFBA1A1A)
private val InkDark = colors(0xFF17161E, 0xFF8D8C99, 0xFFE6E3F5, 0xFFFFB0C8, 0xFFFFB4AB)
private val DuskLight = colors(0xFFF4E9EE, 0xFF7C6E75, 0xFF6E3B5C, 0xFF2D628B, 0xFFBA1A1A)
private val DuskDark = colors(0xFF251C21, 0xFF9A8C93, 0xFFF0B7D9, 0xFF9ACBFF, 0xFFFFB4AB)

/** The board colours of this theme in light or dark mode. */
fun BoardTheme.boardColors(dark: Boolean): BoardColors = when (this) {
    BoardTheme.SLATE -> if (dark) BoardColorsDark else BoardColorsLight
    BoardTheme.SAND -> if (dark) SandDark else SandLight
    BoardTheme.MOSS -> if (dark) MossDark else MossLight
    BoardTheme.INK -> if (dark) InkDark else InkLight
    BoardTheme.DUSK -> if (dark) DuskDark else DuskLight
}
