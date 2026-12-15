package com.postpole.dartlane.ui.settings

import android.app.Activity
import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.postpole.dartlane.ads.ConsentManager
import com.postpole.dartlane.ads.SessionTracker
import com.postpole.dartlane.billing.BillingMessage
import com.postpole.dartlane.billing.Entitlements
import com.postpole.dartlane.billing.ProductIds
import kotlinx.coroutines.flow.map
import com.postpole.dartlane.analytics.Analytics
import com.postpole.dartlane.analytics.AnalyticsEvents
import com.postpole.dartlane.analytics.AnalyticsParams
import com.postpole.dartlane.billing.BillingRepository
import com.postpole.dartlane.data.BackupRepository
import com.postpole.dartlane.data.InvalidBackupException
import com.postpole.dartlane.data.ProgressEraser
import com.postpole.dartlane.data.SettingsRepository
import com.postpole.dartlane.data.ThemeMode
import com.postpole.dartlane.ui.theme.BoardTheme
import com.postpole.dartlane.ui.theme.BoardThemeController
import com.postpole.dartlane.ui.theme.ThemeSelection
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** One-shot results shown as a snackbar. */
sealed interface SettingsEvent {
    data class Exported(val count: Int) : SettingsEvent
    data object ExportFailed : SettingsEvent
    data class Imported(val count: Int) : SettingsEvent
    data object ImportInvalid : SettingsEvent
    data object ImportFailed : SettingsEvent
    data object RestoreChecked : SettingsEvent
    data object RestoreFailed : SettingsEvent
    data object ProgressErased : SettingsEvent
    data object EraseFailed : SettingsEvent
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val billing: BillingRepository,
    private val settings: SettingsRepository,
    private val backup: BackupRepository,
    private val analytics: Analytics,
    private val consent: ConsentManager,
    private val sessions: SessionTracker,
    private val eraser: ProgressEraser,
) : ViewModel() {
    val isPro: StateFlow<Boolean> = billing.isPro
    val entitlements: StateFlow<Entitlements> = billing.entitlements

    /** `formattedPrice` of Remove ads from Play, null while loading. */
    val removeAdsPrice: StateFlow<String?> = billing.price(ProductIds.REMOVE_ADS)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val removeAdsUnavailable: StateFlow<Boolean> = billing.unavailable(ProductIds.REMOVE_ADS)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val privacyOptionsRequired: StateFlow<Boolean> = consent.state.map { it.privacyOptionsRequired }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val billingMessages: Flow<BillingMessage> = billing.messages

    fun buyRemoveAds(activity: Activity) {
        billing.launchPurchase(activity, ProductIds.REMOVE_ADS)
    }

    fun openPrivacyOptions(activity: Activity) = consent.showPrivacyOptions(activity)

    /** `remove_ads_view`: the first time the row is shown in a session. */
    fun onRemoveAdsShown() {
        if (sessions.markRemoveAdsViewed()) {
            analytics.logEvent(AnalyticsEvents.REMOVE_ADS_VIEW)
        }
    }

    val themeMode: StateFlow<ThemeMode> = settings.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeMode.SYSTEM)
    val dynamicColor: StateFlow<Boolean> = settings.dynamicColor
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val boardThemes = BoardThemeController(settings, billing.isPro)

    /** The board colours in use; SLATE while a Pro theme is stored without Pro. */
    val boardTheme: StateFlow<BoardTheme> = boardThemes.effective
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BoardTheme.SLATE)

    private val _proRequests = Channel<String>(Channel.BUFFERED)

    /** Triggers for opening the Pro screen (a locked swatch was tapped). */
    val proRequests: Flow<String> = _proRequests.receiveAsFlow()

    /** Saves [theme], or asks for the Pro screen (`theme_locked`) when it is a Pro theme and Pro isn't owned. */
    fun selectBoardTheme(theme: BoardTheme) {
        viewModelScope.launch {
            val result = boardThemes.select(theme, billing.isPro.value)
            if (result is ThemeSelection.Locked) _proRequests.trySend(result.trigger)
        }
    }

    val hapticsEnabled: StateFlow<Boolean> = settings.hapticsEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { settings.setHapticsEnabled(enabled) }
    }

    val soundEnabled: StateFlow<Boolean> = settings.soundEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { settings.setSoundEnabled(enabled) }
    }

    private val _events = Channel<SettingsEvent>(Channel.BUFFERED)
    val events: Flow<SettingsEvent> = _events.receiveAsFlow()

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settings.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { settings.setDynamicColor(enabled) }
    }

    fun restore() {
        viewModelScope.launch {
            _events.trySend(if (billing.restore()) SettingsEvent.RestoreChecked else SettingsEvent.RestoreFailed)
        }
    }

    /** Erases progress (results, saved game, hint allowance); settings and purchases are kept. */
    fun eraseProgress() {
        viewModelScope.launch {
            try {
                eraser.eraseAll()
                _events.trySend(SettingsEvent.ProgressErased)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                analytics.recordNonFatal(e)
                _events.trySend(SettingsEvent.EraseFailed)
            }
        }
    }

    fun backupFileName(): String = backup.fileName()

    fun exportJson(resolver: ContentResolver, uri: Uri) {
        viewModelScope.launch {
            try {
                val count = withContext(Dispatchers.IO) {
                    val out = resolver.openOutputStream(uri, "wt") ?: error("Could not open $uri for writing")
                    out.use { backup.exportJson(it) }
                }
                analytics.logEvent(AnalyticsEvents.BACKUP_EXPORTED, mapOf(AnalyticsParams.FORMAT to "json"))
                _events.trySend(SettingsEvent.Exported(count))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                analytics.recordNonFatal(BackupException("Export failed", e))
                _events.trySend(SettingsEvent.ExportFailed)
            }
        }
    }

    fun importJson(resolver: ContentResolver, uri: Uri) {
        viewModelScope.launch {
            try {
                val count = withContext(Dispatchers.IO) {
                    val input = resolver.openInputStream(uri) ?: error("Could not open $uri for reading")
                    input.use { backup.importJson(it) }
                }
                analytics.logEvent(AnalyticsEvents.BACKUP_IMPORTED, mapOf(AnalyticsParams.FORMAT to "json"))
                _events.trySend(SettingsEvent.Imported(count))
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvalidBackupException) {
                // User picked a wrong/newer file: expected, not a crash-worthy event.
                _events.trySend(SettingsEvent.ImportInvalid)
            } catch (e: Exception) {
                analytics.recordNonFatal(BackupException("Import failed", e))
                _events.trySend(SettingsEvent.ImportFailed)
            }
        }
    }
}

/** Wraps a backup I/O failure so Crashlytics groups them as one non-fatal type. */
class BackupException(message: String, cause: Throwable) : Exception(message, cause)
