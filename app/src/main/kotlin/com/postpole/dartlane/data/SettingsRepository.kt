package com.postpole.dartlane.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.postpole.dartlane.analytics.Analytics
import com.postpole.dartlane.analytics.NoOpAnalytics
import com.postpole.dartlane.ui.theme.BoardTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.util.Currency
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Currency for [locale] (India -> INR), or USD if the locale has no country/currency. */
fun defaultCurrencyFor(locale: Locale): String =
    try {
        Currency.getInstance(locale).currencyCode
    } catch (_: IllegalArgumentException) {
        "USD"
    } catch (_: NullPointerException) {
        "USD"
    }

/** The settings the game screen reads: haptics, and the one-time tips of levels 1 and 2. */
interface GameSettings {
    val hapticsEnabled: Flow<Boolean>
    val soundEnabled: Flow<Boolean>

    /** True once the tip for [level] was seen; always true for levels without a tip. */
    fun tipSeen(level: Int): Flow<Boolean>

    suspend fun markTipSeen(level: Int)
}

/** Where the chosen board colours are kept. The stored choice is never erased, even without Pro. */
interface BoardThemeStore {
    val boardTheme: Flow<BoardTheme>

    suspend fun setBoardTheme(theme: BoardTheme)
}

@Singleton
class SettingsRepository internal constructor(
    private val dataStore: DataStore<Preferences>,
    private val analytics: Analytics = NoOpAnalytics,
    private val readRetries: Int = 5,
    private val readRetryDelayMs: Long = 1_000,
) : GameSettings, BoardThemeStore {
    /** The constructor Hilt uses; the retry tuning above is only overridden by tests. */
    @Inject constructor(dataStore: DataStore<Preferences>, analytics: Analytics) :
        this(dataStore, analytics, 5, 1_000)

    /**
     * Every read goes through here: a failed DataStore read is recorded as a non-fatal and then reads
     * as "nothing stored", so each setting shows its default instead of crashing a collector. The read
     * is then retried with backoff, so later writes show up once storage recovers.
     */
    private val prefs: Flow<Preferences> = dataStore.data.retryReads(
        maxRetries = readRetries,
        initialDelayMs = readRetryDelayMs,
    ) { e ->
        runCatching { analytics.recordNonFatal(e) }
        emit(emptyPreferences())
    }

    /** The stored board colours (`board_theme`), SLATE until chosen. */
    override val boardTheme: Flow<BoardTheme> = prefs.map { BoardTheme.fromName(it[BOARD_THEME]) }

    override suspend fun setBoardTheme(theme: BoardTheme) {
        dataStore.edit { it[BOARD_THEME] = theme.name }
    }

    /** Whether to use Material You dynamic colours (Android 12+). */
    val dynamicColor: Flow<Boolean> = prefs.map { it[DYNAMIC_COLOR] ?: false }

    val themeMode: Flow<ThemeMode> = prefs.map { prefs ->
        prefs[THEME_MODE]?.let { name -> ThemeMode.entries.firstOrNull { it.name == name } } ?: ThemeMode.SYSTEM
    }

    /** User's choice, or the device-locale currency until they pick one. */
    val defaultCurrency: Flow<String> = prefs.map {
        it[DEFAULT_CURRENCY] ?: defaultCurrencyFor(Locale.getDefault())
    }

    /** Vibration on tap; on until the player turns it off. */
    override val hapticsEnabled: Flow<Boolean> = prefs.map { it[HAPTICS_ENABLED] ?: true }

    /** Game sound effects; on until the player turns them off. */
    override val soundEnabled: Flow<Boolean> = prefs.map { it[SOUND_ENABLED] ?: true }

    override fun tipSeen(level: Int): Flow<Boolean> {
        val key = tipKey(level) ?: return flowOf(true)
        return prefs.map { it[key] ?: false }
    }

    override suspend fun markTipSeen(level: Int) {
        val key = tipKey(level) ?: return
        dataStore.edit { it[key] = true }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        dataStore.edit { it[HAPTICS_ENABLED] = enabled }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        dataStore.edit { it[SOUND_ENABLED] = enabled }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { it[DYNAMIC_COLOR] = enabled }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[THEME_MODE] = mode.name }
    }

    suspend fun setDefaultCurrency(code: String) {
        dataStore.edit { it[DEFAULT_CURRENCY] = code }
    }

    private fun tipKey(level: Int) = when (level) {
        1 -> TIP1_SEEN
        2 -> TIP2_SEEN
        else -> null
    }

    private companion object {
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val TIP1_SEEN = booleanPreferencesKey("tip1_seen")
        val TIP2_SEEN = booleanPreferencesKey("tip2_seen")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val BOARD_THEME = stringPreferencesKey("board_theme")
        val DEFAULT_CURRENCY = stringPreferencesKey("default_currency")
    }
}
