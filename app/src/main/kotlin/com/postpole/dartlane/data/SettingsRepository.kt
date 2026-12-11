package com.postpole.dartlane.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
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

@Singleton
class SettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    /** Whether to use Material You dynamic colours (Android 12+). */
    val dynamicColor: Flow<Boolean> = dataStore.data.map { it[DYNAMIC_COLOR] ?: false }

    val themeMode: Flow<ThemeMode> = dataStore.data.map { prefs ->
        prefs[THEME_MODE]?.let { name -> ThemeMode.entries.firstOrNull { it.name == name } } ?: ThemeMode.SYSTEM
    }

    /** User's choice, or the device-locale currency until they pick one. */
    val defaultCurrency: Flow<String> = dataStore.data.map {
        it[DEFAULT_CURRENCY] ?: defaultCurrencyFor(Locale.getDefault())
    }

    /** Vibration on tap; on until the player turns it off. */
    val hapticsEnabled: Flow<Boolean> = dataStore.data.map { it[HAPTICS_ENABLED] ?: true }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        dataStore.edit { it[HAPTICS_ENABLED] = enabled }
    }

    /** Whether the intro tip of level 1 or 2 has been dismissed by a first exit. Other levels have none. */
    suspend fun isTipSeen(level: Int): Boolean {
        val key = tipKey(level) ?: return true
        return dataStore.data.first()[key] ?: false
    }

    suspend fun setTipSeen(level: Int) {
        val key = tipKey(level) ?: return
        dataStore.edit { it[key] = true }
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

    private companion object {
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val TIP1_SEEN = booleanPreferencesKey("tip1_seen")
        val TIP2_SEEN = booleanPreferencesKey("tip2_seen")

        fun tipKey(level: Int) = when (level) {
            1 -> TIP1_SEEN
            2 -> TIP2_SEEN
            else -> null
        }

        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_CURRENCY = stringPreferencesKey("default_currency")
    }
}
