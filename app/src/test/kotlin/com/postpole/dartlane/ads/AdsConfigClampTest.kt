package com.postpole.dartlane.ads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdsConfigClampTest {
    private fun cfg(key: String, value: String) = AdsConfig.from(mapOf(key to value))

    /** below-min, min, max and above-max, for one integer key. */
    private fun check(key: String, min: Int, max: Int, read: (AdsConfig) -> Int) {
        assertEquals("$key below min", min, read(cfg(key, (min - 1).toString())))
        assertEquals("$key min", min, read(cfg(key, min.toString())))
        assertEquals("$key max", max, read(cfg(key, max.toString())))
        assertEquals("$key above max", max, read(cfg(key, (max + 1).toString())))
        assertEquals("$key far below", min, read(cfg(key, "-100000")))
        assertEquals("$key far above", max, read(cfg(key, "100000")))
    }

    @Test fun noFetch_defaultsApply() {
        val c = AdsConfig.from(emptyMap())
        assertEquals(AdsConfig(), c)
        assertTrue(c.adsEnabled && c.bannerEnabled && c.interstitialEnabled)
        assertFalse(c.rewardedEnabled)
        assertFalse(c.nativeEnabled)
        assertFalse(c.appOpenEnabled)
        assertTrue(c.blockFirstSession)
        assertEquals(3, c.minInstallDays)
        assertEquals(480, c.minIntervalSec)
        assertEquals(1, c.maxPerSession)
        assertEquals(3, c.maxPerDay)
        assertEquals(1, c.rewardedDailyLimit)
        assertEquals("PG", c.maxContentRating)
        assertEquals(10, c.interstitialMinLevel)
        assertEquals(3, c.interstitialEveryLevels)
        assertEquals(3, c.freeHintsPerDay)
    }

    @Test fun unreadableValues_useTheDefault() {
        assertEquals(480, cfg(ConfigKeys.MIN_INTERVAL_SEC, "soon").minIntervalSec)
        assertEquals(480, cfg(ConfigKeys.MIN_INTERVAL_SEC, "").minIntervalSec)
        assertTrue(cfg(ConfigKeys.ADS_ENABLED, "maybe").adsEnabled)
        assertFalse(cfg(ConfigKeys.REWARDED_ENABLED, "maybe").rewardedEnabled)
    }

    @Test fun booleans_areReadAsGiven() {
        assertFalse(cfg(ConfigKeys.ADS_ENABLED, "false").adsEnabled)
        assertFalse(cfg(ConfigKeys.BANNER_ENABLED, "false").bannerEnabled)
        assertFalse(cfg(ConfigKeys.INTERSTITIAL_ENABLED, "false").interstitialEnabled)
        assertTrue(cfg(ConfigKeys.REWARDED_ENABLED, "true").rewardedEnabled)
    }

    @Test fun nativeAndAppOpen_areAlwaysFalse() {
        assertFalse(cfg(ConfigKeys.NATIVE_ENABLED, "true").nativeEnabled)
        assertFalse(cfg(ConfigKeys.APP_OPEN_ENABLED, "true").appOpenEnabled)
    }

    @Test fun blockFirstSession_falseIsIgnored() {
        assertTrue(cfg(ConfigKeys.BLOCK_FIRST_SESSION, "false").blockFirstSession)
        assertTrue(cfg(ConfigKeys.BLOCK_FIRST_SESSION, "true").blockFirstSession)
    }

    @Test fun minInstallDays() = check(ConfigKeys.MIN_INSTALL_DAYS, 2, 30) { it.minInstallDays }

    @Test fun minIntervalSec() = check(ConfigKeys.MIN_INTERVAL_SEC, 300, 3600) { it.minIntervalSec }

    @Test fun maxPerSession() = check(ConfigKeys.MAX_PER_SESSION, 1, 2) { it.maxPerSession }

    @Test fun maxPerDay() = check(ConfigKeys.MAX_PER_DAY, 1, 5) { it.maxPerDay }

    @Test fun rewardedDailyLimit() = check(ConfigKeys.REWARDED_DAILY_LIMIT, 0, 3) { it.rewardedDailyLimit }

    @Test fun interstitialMinLevel() = check(ConfigKeys.INTERSTITIAL_MIN_LEVEL, 10, 50) { it.interstitialMinLevel }

    @Test fun interstitialEveryLevels() = check(ConfigKeys.INTERSTITIAL_EVERY_LEVELS, 3, 10) { it.interstitialEveryLevels }

    @Test fun freeHintsPerDay() = check(ConfigKeys.FREE_HINTS_PER_DAY, 1, 10) { it.freeHintsPerDay }

    @Test fun contentRating_onlyGOrPg() {
        assertEquals("G", cfg(ConfigKeys.MAX_CONTENT_RATING, "G").maxContentRating)
        assertEquals("PG", cfg(ConfigKeys.MAX_CONTENT_RATING, "PG").maxContentRating)
        assertEquals("PG", cfg(ConfigKeys.MAX_CONTENT_RATING, "MA").maxContentRating)
        assertEquals("PG", cfg(ConfigKeys.MAX_CONTENT_RATING, "T").maxContentRating)
        assertEquals("PG", cfg(ConfigKeys.MAX_CONTENT_RATING, "").maxContentRating)
    }

    // The explicit floors from Monetisation (2 Dec 2026).
    @Test fun monetisationFloors() {
        assertEquals(300, cfg(ConfigKeys.MIN_INTERVAL_SEC, "299").minIntervalSec)
        assertEquals(3600, cfg(ConfigKeys.MIN_INTERVAL_SEC, "3601").minIntervalSec)
        assertEquals(1, cfg(ConfigKeys.MAX_PER_DAY, "0").maxPerDay)
        assertEquals(5, cfg(ConfigKeys.MAX_PER_DAY, "6").maxPerDay)
        assertEquals(2, cfg(ConfigKeys.MIN_INSTALL_DAYS, "1").minInstallDays)
        assertEquals(30, cfg(ConfigKeys.MIN_INSTALL_DAYS, "31").minInstallDays)
    }
}
