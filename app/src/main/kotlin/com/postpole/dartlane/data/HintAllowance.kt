package com.postpole.dartlane.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/** The zone whose midnight resets the daily hints. Read on every use, so a zone change is picked up. */
fun interface ZoneSource {
    fun current(): ZoneId
}

/** Free hints per local day, kept in the `progress` DataStore. Levels 1-3 are exempt (see [isUnlimited]). */
@Singleton
class HintAllowance @Inject constructor(
    @param:Named("progress") private val dataStore: DataStore<Preferences>,
    private val clock: Clock,
    private val zone: ZoneSource,
    private val config: HintConfig,
) {
    private fun today(): Long = clock.instant().atZone(zone.current()).toLocalDate().toEpochDay()

    private fun freePerDay(): Int =
        config.freePerDay().coerceIn(HintConfig.MIN_FREE_PER_DAY, HintConfig.MAX_FREE_PER_DAY)

    private fun usedToday(prefs: Preferences): Int =
        if (prefs[HINT_DAY] == today()) prefs[HINTS_USED_TODAY] ?: 0 else 0

    /** Hints left today; re-evaluated against the clock on each emission of the store. */
    val remainingToday: Flow<Int> = dataStore.data.map { (freePerDay() - usedToday(it)).coerceAtLeast(0) }

    /** The current value, read against the clock now (use on resume to catch a midnight). */
    suspend fun remainingNow(): Int = remainingToday.first()

    /** Uses one hint. False, and no change, when none are left today. */
    suspend fun consume(): Boolean {
        var allowed = false
        dataStore.edit { prefs ->
            val used = usedToday(prefs)
            if (used < freePerDay()) {
                prefs[HINT_DAY] = today()
                prefs[HINTS_USED_TODAY] = used + 1
                allowed = true
            }
        }
        return allowed
    }

    companion object {
        /** Levels 1-3 have unlimited hints that don't consume. */
        const val UNLIMITED_THROUGH_LEVEL = 3

        fun isUnlimited(level: Int): Boolean = level <= UNLIMITED_THROUGH_LEVEL

        private val HINT_DAY = longPreferencesKey("hint_day")
        private val HINTS_USED_TODAY = intPreferencesKey("hints_used_today")
    }
}
