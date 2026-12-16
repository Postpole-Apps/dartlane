package com.postpole.dartlane.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.postpole.dartlane.analytics.Analytics
import com.postpole.dartlane.billing.BillingRepository
import com.postpole.dartlane.data.SettingsRepository
import com.postpole.dartlane.data.ThemeMode
import com.postpole.dartlane.ui.theme.BoardTheme
import com.postpole.dartlane.ui.theme.BoardThemeController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class ThemeState(
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    /** The board colours to draw with; already SLATE when a Pro theme is stored without Pro. */
    val boardTheme: BoardTheme = BoardTheme.SLATE,
)

/** Activity-level state: theme for [com.postpole.dartlane.ui.theme.DartlaneTheme] and screen-view logging. */
@HiltViewModel
class MainViewModel @Inject constructor(
    settings: SettingsRepository,
    billing: BillingRepository,
    private val analytics: Analytics,
) : ViewModel() {
    private val boardThemes = BoardThemeController(settings, billing.isPro)

    val theme: StateFlow<ThemeState> =
        combine(settings.themeMode, settings.dynamicColor, boardThemes.effective, ::ThemeState)
            .catch { e ->
                // Reads are already guarded in the repositories; this keeps the activity-level
                // collector from ever crashing, falling back to the default theme.
                if (e is CancellationException) throw e
                runCatching { analytics.recordNonFatal(e) }
                emit(ThemeState())
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeState())

    /** Pro ownership for route gates; null until it has been read. */
    val isPro: StateFlow<Boolean?> = billing.isProOrUnknown

    /** Plain screen views. The Pro screen logs its own `pro_screen_view`, because it carries the trigger. */
    fun onScreen(route: String) {
        analytics.logScreenView(route)
    }
}
