package com.postpole.dartlane.ads

import com.postpole.dartlane.analytics.AnalyticsEvents
import com.postpole.dartlane.billing.Entitlements
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Duration

class ProPromptCoordinatorTest {
    @get:Rule val tmp = TemporaryFolder()
    private var harness: PromptHarness? = null

    @After fun tearDown() {
        harness?.close()
    }

    private fun harness() = PromptHarness(tmp.root).also { harness = it }

    @Test fun firstClears_29NoFire_30Fires_onceEver() = runBlocking {
        val h = harness()
        h.ready()
        h.coordinator.onFirstClear(29)
        assertTrue(h.store.state().pending.isEmpty())
        h.coordinator.onFirstClear(30)
        assertEquals(listOf(PromptTrigger.CLEARS_MILESTONE), h.store.state().pending.map { it.trigger })
        h.coordinator.onFirstClear(31)
        assertEquals(1, h.store.state().pending.size)

        // Shown and gone: a later count never fires it again.
        assertEquals(PromptSurface.SHEET, h.coordinator.evaluate(RestPoint.CLEARED, h.coordinator.context())?.surface)
        assertTrue(h.store.state().pending.isEmpty())
        h.coordinator.onDismissed(DismissMethod.CLOSE)
        h.coordinator.onFirstClear(80)
        assertTrue(h.store.state().pending.isEmpty())
        assertTrue(h.store.state().clearsMilestoneDone)
    }

    @Test fun theThresholdComesFromRemoteConfig() = runBlocking {
        val h = harness()
        h.configSource.set(AdsConfig(proPrompt = ProPromptConfig(clearsThreshold = 45)))
        h.coordinator.onFirstClear(44)
        assertTrue(h.store.state().pending.isEmpty())
        h.coordinator.onFirstClear(45)
        assertEquals(1, h.store.state().pending.size)
    }

    @Test fun chapter2Completion_replacesAPendingChapter1() = runBlocking {
        val h = harness()
        h.coordinator.onChapterComplete(1)
        assertEquals(listOf(1), h.store.state().pending.map { it.chapter })
        h.advance(Duration.ofHours(1))
        h.coordinator.onChapterComplete(2)
        val pending = h.store.state().pending
        assertEquals(listOf(PromptTrigger.CHAPTER_COMPLETE), pending.map { it.trigger })
        assertEquals(listOf(2), pending.map { it.chapter })
    }

    @Test fun aChapterCard_showsAtR2_afterAGame() = runBlocking {
        val h = harness()
        h.ready()
        h.coordinator.onChapterComplete(1)
        h.coordinator.onGameLeft()
        val shown = h.coordinator.evaluate(RestPoint.LEVELS, h.coordinator.context())
        assertEquals(ActivePrompt(PromptTrigger.CHAPTER_COMPLETE, PromptSurface.CARD, RestPoint.LEVELS), shown)
        assertEquals(shown, h.coordinator.active.value)
        assertTrue(h.sessions.proPromptShownThisSession)
        // One automatic prompt per session.
        h.coordinator.onDismissed(DismissMethod.NOT_NOW)
        h.coordinator.onChapterComplete(2)
        h.coordinator.onGameLeft()
        assertNull(h.coordinator.evaluate(RestPoint.LEVELS, h.coordinator.context()))
    }

    @Test fun overlayOpen_defersAndKeepsThePrompt() = runBlocking {
        val h = harness()
        h.ready()
        h.coordinator.onFirstClear(30)
        val ctx = h.coordinator.context(overlayOpen = true)
        val outcome = ProPromptPolicy().evaluate(RestPoint.CLEARED, ctx, h.store.state(), ProPromptConfig(), h.clock.instant())
        assertEquals(ProPromptAction.DEFER, outcome.action)
        assertNull(h.coordinator.evaluate(RestPoint.CLEARED, ctx))
        assertEquals(1, h.store.state().pending.size)
        assertEquals(0, h.events(AnalyticsEvents.PRO_PROMPT_SHOWN).size)
        // Once the overlay is gone, it shows.
        assertEquals(PromptSurface.SHEET, h.coordinator.evaluate(RestPoint.CLEARED, h.coordinator.context())?.surface)
    }

    @Test fun coldStart_showsNothing() = runBlocking {
        val h = harness()
        h.ready()
        h.coordinator.onFirstClear(30)
        h.coordinator.onChapterComplete(1)
        // Nothing evaluates on its own: no prompt, no event, and no session flag.
        assertNull(h.coordinator.active.value)
        assertTrue(h.events(AnalyticsEvents.PRO_PROMPT_SHOWN).isEmpty())
        assertEquals(false, h.sessions.proPromptShownThisSession)
    }

    @Test fun openingLevelsWithoutAGame_showsNothing() = runBlocking {
        val h = harness()
        h.ready()
        h.coordinator.onChapterComplete(1)
        assertNull(h.coordinator.evaluate(RestPoint.LEVELS, h.coordinator.context()))
        h.coordinator.promptFor(RestPoint.LEVELS, h.coordinator.context())
        assertNull(h.coordinator.active.value)
        assertEquals(1, h.store.state().pending.size)
        // After a game, the same visit shows it.
        h.coordinator.onGameLeft()
        assertEquals(PromptTrigger.CHAPTER_COMPLETE, h.coordinator.evaluate(RestPoint.LEVELS, h.coordinator.context())?.trigger)
    }

    @Test fun aHardGate_quietsPromptsFor48Hours() = runBlocking {
        val h = harness()
        h.ready()
        h.coordinator.onChapterComplete(1)
        h.coordinator.onHardGateShown()
        h.coordinator.onGameLeft()
        assertNull(h.coordinator.evaluate(RestPoint.LEVELS, h.coordinator.context()))
        h.advance(Duration.ofHours(48))
        h.coordinator.onGameLeft()
        assertEquals(PromptSurface.CARD, h.coordinator.evaluate(RestPoint.LEVELS, h.coordinator.context())?.surface)
    }

    @Test fun buyingPro_clearsEveryPendingPrompt() = runBlocking {
        val h = harness()
        h.ready()
        h.coordinator.start()
        h.coordinator.onFirstClear(30)
        h.coordinator.onChapterComplete(1)
        h.entitlements.value = Entitlements(ownsPro = true)
        until { h.store.state().pending.isEmpty() }
        assertNull(h.coordinator.evaluate(RestPoint.CLEARED, h.coordinator.context()))
        // And nothing is queued while Pro is owned.
        h.coordinator.onChapterComplete(2)
        assertTrue(h.store.state().pending.isEmpty())
    }

    @Test fun dismissalsAndTheButton_areRecorded() = runBlocking {
        val h = harness()
        h.ready()
        h.coordinator.onFirstClear(30)
        h.coordinator.evaluate(RestPoint.CLEARED, h.coordinator.context())
        h.coordinator.onDismissed(DismissMethod.SWIPE)
        until { h.store.state().sheetDismissals == 1 }
        assertNull(h.coordinator.active.value)

        h.advance(Duration.ofDays(1))
        h.sessions.onBackground()
        h.advance(Duration.ofHours(1))
        h.sessions.onForeground()
        h.coordinator.onChapterComplete(1)
        h.coordinator.onGameLeft()
        h.coordinator.evaluate(RestPoint.LEVELS, h.coordinator.context())
        h.coordinator.onCta()
        assertTrue(h.coordinator.consumeCta())
        assertEquals(false, h.coordinator.consumeCta())
        assertEquals(1, h.events(AnalyticsEvents.PRO_PROMPT_CTA_TAP).size)
    }
}
