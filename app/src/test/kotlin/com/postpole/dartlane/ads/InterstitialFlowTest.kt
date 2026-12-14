package com.postpole.dartlane.ads

import android.app.Activity
import com.postpole.dartlane.billing.Entitlements
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import java.time.Duration

/** The hook, the controller and the stored counters working together (fake SDK). */
@RunWith(RobolectricTestRunner::class)
class InterstitialFlowTest {
    @get:Rule val tmp = TemporaryFolder()
    private val activity: Activity = Robolectric.buildActivity(Activity::class.java).get()
    private var harness: AdsHarness? = null

    @After fun tearDown() {
        harness?.close()
    }

    /** Session 2, install day 3, consent done, in the foreground. */
    private fun ready(): Triple<AdsHarness, FakeInterstitial, AdsLevelFlowHooks> {
        val h = AdsHarness(tmp.root).also { harness = it }
        h.consent.onActivityResumed(activity)
        runBlocking {
            h.sessions.onForeground() // session 1, the install day
            h.sessions.onBackground()
            h.clock.now = h.clock.now.plus(Duration.ofDays(3))
            h.sessions.onForeground() // back after 3 days: session 2, install day 3
        }
        h.ads.onForeground()
        val ad = FakeInterstitial().also { h.sdk.nextInterstitial = it }
        val controller = InterstitialController(h.sdk, h.ads, h.store, h.clock, h.analytics).also { it.start(h.scope) }
        return Triple(h, ad, AdsLevelFlowHooks(controller))
    }

    @Test fun thirdFirstClearFromLevel10_showsTheAdOnce() = runBlocking {
        val (h, ad, hooks) = ready()
        assertTrue(h.sessions.sessionNumber >= 2)
        assertTrue(h.sessions.installDay >= 3)
        // Three first clears, levels 8-10: the counter reaches 3 only at the third, and the level is 10.
        for (level in 8..10) {
            hooks.onLevelCleared(level, firstClear = true)
            hooks.beforeLeavingCleared(activity, level)
            if (level < 10) assertEquals(0, ad.shown)
        }
        assertEquals(1, ad.shown)
        assertEquals(0, h.store.history().firstClearsSinceLastInterstitial)
        // The next level clears at once: capped for this session and by the interval.
        h.sdk.nextInterstitial = ad
        repeat(3) { hooks.onLevelCleared(11 + it, firstClear = true) }
        hooks.beforeLeavingCleared(activity, 13)
        assertEquals(1, ad.shown)
    }

    @Test fun replays_neverAdvanceTheCounterOrShow() = runBlocking {
        val (h, ad, hooks) = ready()
        repeat(10) {
            hooks.onLevelCleared(9_999, firstClear = false)
            hooks.beforeLeavingCleared(activity, 9_999)
        }
        assertEquals(0, ad.shown)
        assertEquals(0, h.store.history().firstClearsSinceLastInterstitial)
    }

    @Test fun removeAdsBoughtMidSession_discardsThePreloadedAd() = runBlocking {
        val (h, ad, hooks) = ready()
        for (level in 8..9) hooks.onLevelCleared(level, firstClear = true)
        hooks.onLevelCleared(10, firstClear = true) // preloads
        h.entitlements.value = Entitlements(ownsRemoveAds = true)
        hooks.beforeLeavingCleared(activity, 10)
        assertEquals(0, ad.shown)
    }

    @Test fun neverShowsInTheBackground() = runBlocking {
        val (h, ad, hooks) = ready()
        for (level in 8..10) hooks.onLevelCleared(level, firstClear = true)
        h.ads.onBackground()
        hooks.beforeLeavingCleared(activity, 10)
        assertEquals(0, ad.shown)
    }
}
