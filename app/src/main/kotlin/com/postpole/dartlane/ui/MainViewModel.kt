package com.postpole.dartlane.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.postpole.dartlane.analytics.Analytics
import com.postpole.dartlane.analytics.AnalyticsEvents
import com.postpole.dartlane.data.SettingsRepository
import com.postpole.dartlane.data.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class ThemeState(val mode: ThemeMode = ThemeMode.SYSTEM, val dynamicColor: Boolean = false)

/** Activity-level state: theme for [com.postpole.dartlane.ui.theme.DartlaneTheme] and screen-view logging. */
@HiltViewModel
class MainViewModel @Inject constructor(
    settings: SettingsRepository,
    private val analytics: Analytics,
) : ViewModel() {

    val theme: StateFlow<ThemeState> = combine(settings.themeMode, settings.dynamicColor, ::ThemeState)
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeState())

    fun onScreen(route: String) {
        analytics.logScreenView(route)
        if (route == Routes.PRO) analytics.logEvent(AnalyticsEvents.PRO_SCREEN_VIEW)
    }
}
