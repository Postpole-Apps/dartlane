package com.postpole.dartlane.ads

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import java.time.Instant

/** What is persisted about ads shown. */
data class AdsHistory(
    val firstClearsSinceLastInterstitial: Int = 0,
    val interstitialTimes: List<Instant> = emptyList(),
    val rewardTimes: List<Instant> = emptyList(),
)

/** Persists the interstitial counter, the times ads were shown and the rewarded hints earned. */
class AdsStore(private val dataStore: DataStore<Preferences>) {

    suspend fun history(): AdsHistory {
        val prefs = dataStore.data.first()
        return AdsHistory(
            firstClearsSinceLastInterstitial = prefs[FIRST_CLEARS] ?: 0,
            interstitialTimes = decode(prefs[INTERSTITIAL_TIMES]),
            rewardTimes = decode(prefs[REWARD_TIMES]),
        )
    }

    /** +1 on each first clear (never on a replay). Returns the new count. */
    suspend fun recordFirstClear(): Int {
        var count = 0
        dataStore.edit {
            count = (it[FIRST_CLEARS] ?: 0) + 1
            it[FIRST_CLEARS] = count
        }
        return count
    }

    /** An interstitial was shown: the counter goes back to 0. */
    suspend fun recordInterstitialShown(at: Instant) {
        dataStore.edit {
            it[FIRST_CLEARS] = 0
            it[INTERSTITIAL_TIMES] = encode(decode(it[INTERSTITIAL_TIMES]) + at)
        }
    }

    suspend fun recordReward(at: Instant) {
        dataStore.edit { it[REWARD_TIMES] = encode(decode(it[REWARD_TIMES]) + at) }
    }

    private fun decode(raw: String?): List<Instant> =
        raw.orEmpty().split(',').mapNotNull { it.toLongOrNull()?.let(Instant::ofEpochMilli) }

    /** Only the newest few are kept: the policy needs today's count and the last time. */
    private fun encode(times: List<Instant>): String =
        times.sorted().takeLast(MAX_KEPT).joinToString(",") { it.toEpochMilli().toString() }

    private companion object {
        const val MAX_KEPT = 12
        val FIRST_CLEARS = intPreferencesKey("ads_first_clears_since_interstitial")
        val INTERSTITIAL_TIMES = stringPreferencesKey("ads_interstitial_times")
        val REWARD_TIMES = stringPreferencesKey("ads_reward_times")
    }
}
