package com.postpole.dartlane.ads

import com.postpole.dartlane.billing.Entitlements
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** The one banner placement. No banner on the board, the cleared card, Settings, Pro, sheets or dialogs. */
enum class BannerScreen { LEVELS }

enum class InterstitialTrigger { AFTER_LEVEL_CLEARED }

/** Everything the policy looks at. Built by [AdsController]; plain data so tests can fill it in. */
data class AdsState(
    val config: AdsConfig = AdsConfig(),
    val entitlements: Entitlements = Entitlements(),
    val consentResolved: Boolean = false,
    val canRequestAds: Boolean = false,
    val sessionNumber: Int = 0,
    /** Local days since the first launch. */
    val installDay: Int = 0,
    val interstitialsThisSession: Int = 0,
    val proPromptShownThisSession: Boolean = false,
    /** First clears since the last interstitial was shown. */
    val firstClearsSinceLastInterstitial: Int = 0,
    /** When interstitials were shown, newest last (recent ones only). */
    val interstitialTimes: List<Instant> = emptyList(),
    /** When rewarded hints were earned (recent ones only). */
    val rewardTimes: List<Instant> = emptyList(),
    val foreground: Boolean = true,
) {
    /** Consent is settled and the SDK may be asked for ads. */
    val adsPossible: Boolean get() = consentResolved && canRequestAds
}

/** A level that has just been cleared. A replay is never a first clear. */
data class ClearedLevel(val level: Int, val firstClear: Boolean)

/** All placement and cap rules in one pure place. Time comes from [clock] and [zone]. */
class AdsPolicy(private val clock: Clock, private val zone: ZoneId) {

    fun bannerAllowed(state: AdsState, screen: BannerScreen = BannerScreen.LEVELS): Boolean = when (screen) {
        BannerScreen.LEVELS ->
            state.config.adsEnabled && state.config.bannerEnabled &&
                !state.entitlements.adsHidden &&
                state.adsPossible
    }

    fun interstitialAllowed(
        state: AdsState,
        cleared: ClearedLevel,
        trigger: InterstitialTrigger = InterstitialTrigger.AFTER_LEVEL_CLEARED,
    ): Boolean = when (trigger) {
        InterstitialTrigger.AFTER_LEVEL_CLEARED ->
            interstitialRulesPass(state, cleared) &&
                state.firstClearsSinceLastInterstitial >= state.config.interstitialEveryLevels
    }

    /**
     * Whether it is worth loading an interstitial now: every rule passes except the
     * first-clears count, which the next clear may still satisfy.
     */
    fun interstitialPreloadAllowed(state: AdsState, cleared: ClearedLevel): Boolean =
        interstitialRulesPass(state, cleared)

    fun rewardedAllowed(state: AdsState): Boolean =
        state.config.adsEnabled && state.config.rewardedEnabled &&
            !state.entitlements.adsHidden &&
            state.adsPossible &&
            countToday(state.rewardTimes) < state.config.rewardedDailyLimit

    private fun interstitialRulesPass(state: AdsState, cleared: ClearedLevel): Boolean {
        val c = state.config
        if (!(c.adsEnabled && c.interstitialEnabled)) return false
        if (state.entitlements.adsHidden) return false
        if (!state.adsPossible) return false
        if (state.sessionNumber <= 1) return false
        if (state.installDay < c.minInstallDays) return false
        if (!cleared.firstClear) return false
        if (cleared.level < c.interstitialMinLevel) return false
        val last = state.interstitialTimes.maxOrNull()
        if (last != null && clock.millis() - last.toEpochMilli() < c.minIntervalSec * 1_000L) return false
        if (state.interstitialsThisSession >= c.maxPerSession) return false
        if (countToday(state.interstitialTimes) >= c.maxPerDay) return false
        if (state.proPromptShownThisSession) return false
        return state.foreground
    }

    private fun countToday(times: List<Instant>): Int {
        val today = clock.instant().atZone(zone).toLocalDate()
        return times.count { it.atZone(zone).toLocalDate() == today }
    }
}

/** How the banner slot looks. HIDDEN and COLLAPSED take no space; HIDDEN makes no request. */
enum class BannerSlotState { HIDDEN, LOADING, LOADED, COLLAPSED }

/** How the last banner request went. */
enum class BannerLoad { LOADING, LOADED, FAILED }

/** Reserve-then-collapse: reserve the space while loading, collapse on failure or no fill. */
fun bannerSlotState(allowed: Boolean, load: BannerLoad): BannerSlotState = when {
    !allowed -> BannerSlotState.HIDDEN
    load == BannerLoad.LOADING -> BannerSlotState.LOADING
    load == BannerLoad.LOADED -> BannerSlotState.LOADED
    else -> BannerSlotState.COLLAPSED
}
