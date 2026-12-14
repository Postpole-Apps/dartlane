package com.postpole.dartlane.ads

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * A session is a cold start, or a return after [SESSION_GAP_MS] (30 min) or more in the background.
 * [sessionNumber] is persisted; the per-session flags reset when a new session starts.
 */
class SessionTracker(
    private val dataStore: DataStore<Preferences>,
    private val clock: Clock,
    private val zone: () -> ZoneId = { clock.zone },
) {
    private val number = AtomicInteger(0)
    private val firstLaunchDay = AtomicLong(Long.MIN_VALUE)
    private val interstitials = AtomicInteger(0)
    private val proPrompt = AtomicBoolean(false)
    private val removeAdsViewed = AtomicBoolean(false)

    /** When the app last went to the background; null on a cold start. */
    private val backgroundedAt = AtomicLong(NOT_BACKGROUNDED)

    /** 1 for the first session ever; 0 until the first [onForeground]. */
    val sessionNumber: Int get() = number.get()

    /** Local days since the first launch. */
    val installDay: Int
        get() {
            val first = firstLaunchDay.get()
            return if (first == Long.MIN_VALUE) 0 else (today() - first).toInt().coerceAtLeast(0)
        }

    val interstitialsThisSession: Int get() = interstitials.get()
    val interstitialShownThisSession: Boolean get() = interstitials.get() > 0
    val proPromptShownThisSession: Boolean get() = proPrompt.get()

    fun markInterstitialShown() {
        interstitials.incrementAndGet()
    }

    fun markProPromptShown() {
        proPrompt.set(true)
    }

    /** True the first time it is called in a session, so `remove_ads_view` is logged once per session. */
    fun markRemoveAdsViewed(): Boolean = removeAdsViewed.compareAndSet(false, true)

    /** App came to the foreground (process start). Starts a new session on a cold start or after 30 min away. */
    suspend fun onForeground() {
        val away = backgroundedAt.getAndSet(NOT_BACKGROUNDED)
        val newSession = away == NOT_BACKGROUNDED || clock.millis() - away >= SESSION_GAP_MS
        if (!newSession) return
        val today = today()
        var persisted = 0
        var first = today
        dataStore.edit {
            persisted = (it[SESSION_NUMBER] ?: 0) + 1
            first = it[FIRST_LAUNCH_DAY] ?: today
            it[SESSION_NUMBER] = persisted
            it[FIRST_LAUNCH_DAY] = first
        }
        firstLaunchDay.set(first)
        interstitials.set(0)
        proPrompt.set(false)
        removeAdsViewed.set(false)
        number.set(persisted)
    }

    /** App went to the background. */
    fun onBackground() {
        backgroundedAt.set(clock.millis())
    }

    /** Reads the stored values without starting a session (used by tests and diagnostics). */
    suspend fun storedSessionNumber(): Int = dataStore.data.first()[SESSION_NUMBER] ?: 0

    private fun today(): Long = clock.instant().atZone(zone()).toLocalDate().toEpochDay()

    companion object {
        const val SESSION_GAP_MS = 30L * 60 * 1000
        private const val NOT_BACKGROUNDED = Long.MIN_VALUE
        private val SESSION_NUMBER = intPreferencesKey("ads_session_number")
        private val FIRST_LAUNCH_DAY = longPreferencesKey("ads_first_launch_day")
    }
}
