package com.postpole.dartlane.ads

import android.app.Activity
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import java.time.Duration

/** The Pro prompt is asked before the interstitial at R1, so the prompt wins and the ad does not follow. */
@RunWith(RobolectricTestRunner::class)
class ProPromptInterstitialTest {
    @get:Rule val tmp = TemporaryFolder()
    private val activity: Activity = Robolectric.buildActivity(Activity::class.java).get()
    private var harness: AdsHarness? = null

    @After fun tearDown() {
        harness?.close()
    }

    private class Setup(
        val h: AdsHarness,
        val ad: FakeInterstitial,
        val prompts: ProPromptCoordinator,
        val hooks: AdsLevelFlowHooks,
    )

    /** Session 3, install day 3, consent done; an interstitial and a milestone are both due on level 10. */
    private fun ready(): Setup {
        val h = AdsHarness(tmp.root).also { harness = it }
        h.consent.onActivityResumed(activity)
        runBlocking {
            h.sessions.onForeground()
            h.sessions.onBackground()
            h.clock.now = h.clock.now.plus(Duration.ofDays(3))
            h.sessions.onForeground()
            h.sessions.onBackground()
            h.clock.now = h.clock.now.plus(Duration.ofHours(1))
            h.sessions.onForeground()
        }
        h.ads.onForeground()
        val ad = FakeInterstitial().also { h.sdk.nextInterstitial = it }
        val controller = InterstitialController(h.sdk, h.ads, h.store, h.clock, h.analytics).also { it.start(h.scope) }
        val prompts = ProPromptCoordinator(
            store = ProPromptStore(h.dataStore),
            sessions = h.sessions,
            configSource = h.configSource,
            entitlements = h.entitlements,
            price = flowOf(null),
            policy = ProPromptPolicy(),
            clock = h.clock,
            analytics = h.analytics,
            scope = h.scope,
        )
        return Setup(h, ad, prompts, AdsLevelFlowHooks(controller, prompts))
    }

    /** Three first clears from level 8, so an interstitial is due when level 10 is left. */
    private suspend fun clearUpTo10(s: Setup) {
        for (level in 8..10) s.hooks.onLevelCleared(level, firstClear = true)
    }

    @Test fun atR1_theSheetShows_andNoInterstitialFollows() = runBlocking {
        val s = ready()
        clearUpTo10(s)
        s.prompts.onFirstClear(30)
        val state = s.h.ads.state()
        assertTrue(s.h.ads.policy.interstitialAllowed(state, FIRST_CLEAR_10))

        val leaving = async { s.hooks.beforeLeavingCleared(activity, 10) }
        // The hook waits for the sheet to close.
        while (s.prompts.active.value == null) kotlinx.coroutines.yield()
        assertEquals(PromptSurface.SHEET, s.prompts.active.value?.surface)
        assertFalse(leaving.isCompleted)
        s.prompts.onDismissed(DismissMethod.NOT_NOW)
        leaving.await()

        assertEquals(0, s.ad.shown)
        assertTrue(s.h.sessions.proPromptShownThisSession)
        assertFalse(s.h.ads.policy.interstitialAllowed(s.h.ads.state(), FIRST_CLEAR_10))
    }

    @Test fun anInterstitialEarlierInTheSession_defersTheSheetToTheNextSession() = runBlocking {
        val s = ready()
        clearUpTo10(s)
        s.h.sessions.markInterstitialShown()
        s.prompts.onFirstClear(30)
        assertNull(s.prompts.evaluate(RestPoint.CLEARED, s.prompts.context()))
        assertEquals(1, ProPromptStore(s.h.dataStore).state().pending.size)

        // The next session (after 30 min away): the same pending sheet shows at the next R1.
        s.h.sessions.onBackground()
        s.h.clock.now = s.h.clock.now.plus(Duration.ofHours(1))
        s.h.sessions.onForeground()
        val shown = s.prompts.evaluate(RestPoint.CLEARED, s.prompts.context())
        assertEquals(PromptSurface.SHEET, shown?.surface)
    }

    @Test fun withNothingDue_theInterstitialRunsAsBefore() = runBlocking {
        val s = ready()
        clearUpTo10(s)
        s.hooks.beforeLeavingCleared(activity, 10)
        assertEquals(1, s.ad.shown)
        assertFalse(s.h.sessions.proPromptShownThisSession)
    }
}
