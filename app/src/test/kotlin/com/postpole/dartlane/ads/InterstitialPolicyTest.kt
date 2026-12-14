package com.postpole.dartlane.ads

import com.postpole.dartlane.billing.Entitlements
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** One test per rule, each at n-1 / n / n+1. */
class InterstitialPolicyTest {
    private val policy = policyAt()
    private fun ok(state: AdsState, cleared: ClearedLevel = FIRST_CLEAR_10) =
        policy.interstitialAllowed(state, cleared)

    @Test fun baseline_isAllowed() = assertTrue(ok(allowingState()))

    @Test fun session1_blocked() {
        assertFalse(ok(allowingState().copy(sessionNumber = 0)))
        assertFalse(ok(allowingState().copy(sessionNumber = 1)))
        assertTrue(ok(allowingState().copy(sessionNumber = 2)))
        assertTrue(ok(allowingState().copy(sessionNumber = 3)))
    }

    @Test fun installDay_2Blocked_3Allowed() {
        assertFalse(ok(allowingState().copy(installDay = 2)))
        assertTrue(ok(allowingState().copy(installDay = 3)))
        assertTrue(ok(allowingState().copy(installDay = 4)))
    }

    @Test fun level_9Blocked_10Allowed() {
        assertFalse(ok(allowingState(), ClearedLevel(9, true)))
        assertTrue(ok(allowingState(), ClearedLevel(10, true)))
        assertTrue(ok(allowingState(), ClearedLevel(11, true)))
    }

    @Test fun replay_blocked() {
        assertFalse(ok(allowingState(), ClearedLevel(10, firstClear = false)))
        assertFalse(ok(allowingState(), ClearedLevel(9_999, firstClear = false)))
        assertTrue(ok(allowingState(), ClearedLevel(10, firstClear = true)))
    }

    @Test fun firstClearsSinceLast_2Blocked_3Allowed() {
        assertFalse(ok(allowingState().copy(firstClearsSinceLastInterstitial = 1)))
        assertFalse(ok(allowingState().copy(firstClearsSinceLastInterstitial = 2)))
        assertTrue(ok(allowingState().copy(firstClearsSinceLastInterstitial = 3)))
        assertTrue(ok(allowingState().copy(firstClearsSinceLastInterstitial = 4)))
    }

    private fun lastShown(secondsAgo: Long) = allowingState().copy(interstitialTimes = listOf(NOON.minusSeconds(secondsAgo)))

    @Test fun interval_479Blocked_480Allowed() {
        assertFalse(ok(lastShown(478)))
        assertFalse(ok(lastShown(479)))
        assertTrue(ok(lastShown(480)))
        assertTrue(ok(lastShown(481)))
    }

    @Test fun perSession_secondBlocked() {
        assertTrue(ok(allowingState().copy(interstitialsThisSession = 0)))
        assertFalse(ok(allowingState().copy(interstitialsThisSession = 1)))
        assertFalse(ok(allowingState().copy(interstitialsThisSession = 2)))
        // With the cap raised to 2 the second is fine and the third is not.
        val two = allowingState().copy(config = AdsConfig(maxPerSession = 2))
        assertTrue(ok(two.copy(interstitialsThisSession = 1)))
        assertFalse(ok(two.copy(interstitialsThisSession = 2)))
    }

    private fun shownToday(count: Int) = allowingState().copy(
        // Hours apart, all on the same local day as NOON and all more than 480 s ago.
        interstitialTimes = List(count) { NOON.minus(Duration.ofHours(1L + it)) },
    )

    @Test fun perDay_fourthBlocked() {
        assertTrue(ok(shownToday(2)))
        assertFalse(ok(shownToday(3)))
        assertFalse(ok(shownToday(4)))
    }

    @Test fun perDay_yesterdayDoesNotCount_andTheZoneDecidesWhereTheDayEnds() {
        val yesterday = Instant.parse("2026-12-13T23:59:59Z")
        val old = allowingState().copy(interstitialTimes = List(3) { yesterday.minusSeconds(it * 1_000L) })
        assertTrue(ok(old))
        // 06:00-08:00 UTC are all "today" in UTC, so three of them block.
        val morning = allowingState().copy(
            interstitialTimes = listOf("T06", "T07", "T08").map { Instant.parse("2026-12-14${it}:00:00Z") },
        )
        assertFalse(ok(morning))
        // In UTC-11 it is only 01:00 local at NOON, so those same instants were still "yesterday".
        val zone = ZoneId.of("Pacific/Pago_Pago")
        val behind = AdsPolicy(java.time.Clock.fixed(NOON, zone), zone)
        assertTrue(behind.interstitialAllowed(morning, FIRST_CLEAR_10))
    }

    @Test fun adsHidden_blocked_forEachProduct() {
        assertFalse(ok(allowingState().copy(entitlements = Entitlements(ownsRemoveAds = true))))
        assertFalse(ok(allowingState().copy(entitlements = Entitlements(ownsPro = true))))
        assertFalse(ok(allowingState().copy(entitlements = Entitlements(ownsPro = true, ownsRemoveAds = true))))
        assertTrue(ok(allowingState().copy(entitlements = Entitlements())))
    }

    @Test fun consentUnresolved_blocked() {
        assertFalse(ok(allowingState().copy(consentResolved = false)))
        assertFalse(ok(allowingState().copy(consentResolved = true, canRequestAds = false)))
        assertTrue(ok(allowingState().copy(consentResolved = true, canRequestAds = true)))
    }

    @Test fun proPromptShownThisSession_blocked() {
        assertFalse(ok(allowingState().copy(proPromptShownThisSession = true)))
        assertTrue(ok(allowingState().copy(proPromptShownThisSession = false)))
    }

    @Test fun background_blocked() {
        assertFalse(ok(allowingState().copy(foreground = false)))
    }

    @Test fun remoteSwitches_block() {
        assertFalse(ok(allowingState().copy(config = AdsConfig(adsEnabled = false))))
        assertFalse(ok(allowingState().copy(config = AdsConfig(interstitialEnabled = false))))
    }

    @Test fun preload_ignoresOnlyTheFirstClearsCount() {
        val shortOnCount = allowingState().copy(firstClearsSinceLastInterstitial = 2)
        assertFalse(ok(shortOnCount))
        assertTrue(policy.interstitialPreloadAllowed(shortOnCount, FIRST_CLEAR_10))
        assertFalse(policy.interstitialPreloadAllowed(shortOnCount.copy(sessionNumber = 1), FIRST_CLEAR_10))
        assertFalse(policy.interstitialPreloadAllowed(shortOnCount.copy(entitlements = Entitlements(ownsRemoveAds = true)), FIRST_CLEAR_10))
    }
}
