package com.postpole.dartlane.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.ZoneId

/** What the game needs from the daily hint budget. */
interface HintBudget {
    /** Free hints left today. */
    val remainingToday: Flow<Int>

    /** Uses one hint. False, with nothing changed, when none are left. */
    suspend fun consume(): Boolean

    /** Adds exactly one hint to today's budget (an earned rewarded hint). */
    suspend fun grantOne()
}

/** Levels up to this one give unlimited hints that never use the daily budget. */
const val UNLIMITED_HINT_MAX_LEVEL = 3

/**
 * Free hints per local day, kept in the `progress` DataStore as `hint_day` (epoch day) and
 * `hints_used_today`. The count resets when the local epoch day changes; [zone] is read each time,
 * so a change of time zone uses the current one.
 */
class HintAllowance(
    private val dataStore: DataStore<Preferences>,
    private val clock: Clock,
    private val config: HintConfig,
    private val zone: () -> ZoneId = { clock.zone },
) : HintBudget {
    private fun today(): Long = clock.instant().atZone(zone()).toLocalDate().toEpochDay()

    private fun freeLimit(): Int =
        config.freePerDay.coerceIn(HintConfig.MIN_FREE_PER_DAY, HintConfig.MAX_FREE_PER_DAY)

    private fun usedToday(prefs: Preferences, day: Long): Int =
        if (prefs[HINT_DAY] == day) prefs[HINTS_USED] ?: 0 else 0

    private fun bonusToday(prefs: Preferences, day: Long): Int =
        if (prefs[HINT_DAY] == day) prefs[HINTS_BONUS] ?: 0 else 0

    private fun limit(prefs: Preferences, day: Long): Int = freeLimit() + bonusToday(prefs, day)

    override val remainingToday: Flow<Int> = dataStore.data.map { prefs ->
        val day = today()
        (limit(prefs, day) - usedToday(prefs, day)).coerceAtLeast(0)
    }

    override suspend fun consume(): Boolean {
        var allowed = false
        dataStore.edit { prefs ->
            val day = today()
            val used = usedToday(prefs, day)
            if (used < limit(prefs, day)) {
                val bonus = bonusToday(prefs, day)
                prefs[HINT_DAY] = day
                prefs[HINTS_USED] = used + 1
                prefs[HINTS_BONUS] = bonus
                allowed = true
            }
        }
        return allowed
    }

    override suspend fun grantOne() {
        dataStore.edit { prefs ->
            val day = today()
            val used = usedToday(prefs, day)
            val bonus = bonusToday(prefs, day)
            prefs[HINT_DAY] = day
            prefs[HINTS_USED] = used
            prefs[HINTS_BONUS] = bonus + 1
        }
    }

    private companion object {
        val HINT_DAY = HintKeys.DAY
        val HINTS_USED = HintKeys.USED
        val HINTS_BONUS = HintKeys.BONUS
    }
}

/** The hint-allowance keys in the `progress` DataStore (shared so erasing progress can remove them). */
internal object HintKeys {
    val DAY = longPreferencesKey("hint_day")
    val USED = intPreferencesKey("hints_used_today")
    val BONUS = intPreferencesKey("hints_bonus_today")
}
