package com.postpole.dartlane.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** "Slate Lane" colour schemes (seed #3D5A98, muted coral accent). */
val SlateLaneLight: ColorScheme = lightColorScheme(
    primary = Color(0xFF405D9B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD9E2FF),
    onPrimaryContainer = Color(0xFF001944),
    secondary = Color(0xFF575E71),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCE2F9),
    onSecondaryContainer = Color(0xFF141B2C),
    tertiary = Color(0xFF9C432E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDAD2),
    onTertiaryContainer = Color(0xFF3D0700),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFBF8FD),
    onBackground = Color(0xFF1B1B1F),
    surface = Color(0xFFFBF8FD),
    onSurface = Color(0xFF1B1B1F),
    onSurfaceVariant = Color(0xFF44464F),
    surfaceContainerLow = Color(0xFFF5F3F7),
    surfaceContainer = Color(0xFFEFEDF1),
    surfaceContainerHigh = Color(0xFFE9E7EC),
    surfaceContainerHighest = Color(0xFFE3E2E6),
    outline = Color(0xFF757780),
    outlineVariant = Color(0xFFC5C6D0),
    inverseSurface = Color(0xFF303034),
    inverseOnSurface = Color(0xFFF2F0F4),
    inversePrimary = Color(0xFFAFC6FF),
)

val SlateLaneDark: ColorScheme = darkColorScheme(
    primary = Color(0xFFAFC6FF),
    onPrimary = Color(0xFF062D6A),
    primaryContainer = Color(0xFF264582),
    onPrimaryContainer = Color(0xFFD9E2FF),
    secondary = Color(0xFFBFC6DC),
    onSecondary = Color(0xFF293042),
    secondaryContainer = Color(0xFF404659),
    onSecondaryContainer = Color(0xFFDCE2F9),
    tertiary = Color(0xFFFFB4A3),
    onTertiary = Color(0xFF5E1605),
    tertiaryContainer = Color(0xFF7D2C19),
    onTertiaryContainer = Color(0xFFFFDAD2),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF121316),
    onBackground = Color(0xFFE3E2E6),
    surface = Color(0xFF121316),
    onSurface = Color(0xFFE3E2E6),
    onSurfaceVariant = Color(0xFFC5C6D0),
    surfaceContainerLow = Color(0xFF1B1B1F),
    surfaceContainer = Color(0xFF1F1F23),
    surfaceContainerHigh = Color(0xFF292A2D),
    surfaceContainerHighest = Color(0xFF343438),
    outline = Color(0xFF8F9099),
    outlineVariant = Color(0xFF44464F),
    inverseSurface = Color(0xFFE3E2E6),
    inverseOnSurface = Color(0xFF303034),
    inversePrimary = Color(0xFF405D9B),
)

/** Game-specific colours, provided through [LocalBoardColors]. */
@Immutable
data class BoardColors(
    val boardBackground: Color,
    val gridDot: Color,
    val dart: Color,
    val dartHint: Color,
    val dartBump: Color,
)

val BoardColorsLight = BoardColors(
    boardBackground = Color(0xFFEFEDF1),
    gridDot = Color(0xFF757780),
    dart = Color(0xFF405D9B),
    dartHint = Color(0xFF9C432E),
    dartBump = Color(0xFFBA1A1A),
)

val BoardColorsDark = BoardColors(
    boardBackground = Color(0xFF1F1F23),
    gridDot = Color(0xFF8F9099),
    dart = Color(0xFFAFC6FF),
    dartHint = Color(0xFFFFB4A3),
    dartBump = Color(0xFFFFB4AB),
)

val LocalBoardColors = staticCompositionLocalOf { BoardColorsLight }
