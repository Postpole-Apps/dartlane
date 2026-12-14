package com.postpole.dartlane.ui.theme

import com.postpole.dartlane.data.BoardThemeStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** What happened when a swatch was tapped. */
sealed interface ThemeSelection {
    /** The theme was saved. */
    data object Saved : ThemeSelection

    /** A Pro theme without Pro: nothing changed, open the Pro screen with [trigger]. */
    data class Locked(val trigger: String) : ThemeSelection
}

/**
 * Board colour choice with the Pro gate. The stored choice is kept as is; what is drawn is
 * [BoardTheme.effective] of it, so a refund falls back to SLATE and a re-purchase restores the choice.
 */
class BoardThemeController(
    private val store: BoardThemeStore,
    private val ownsPro: Flow<Boolean>,
) {
    /** The stored choice (may be a Pro theme the player no longer owns). */
    val selected: Flow<BoardTheme> = store.boardTheme

    /** The theme to draw with. */
    val effective: Flow<BoardTheme> = combine(store.boardTheme, ownsPro, BoardTheme::effective)

    /** Saves [theme], unless it is a Pro theme and [isPro] is false (a hard gate, trigger `theme_locked`). */
    suspend fun select(theme: BoardTheme, isPro: Boolean): ThemeSelection {
        if (theme.isPro && !isPro) return ThemeSelection.Locked(TRIGGER_THEME_LOCKED)
        store.setBoardTheme(theme)
        return ThemeSelection.Saved
    }

    companion object {
        const val TRIGGER_THEME_LOCKED = "theme_locked"
    }
}
