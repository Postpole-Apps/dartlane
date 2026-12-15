package com.postpole.dartlane.ads

import com.postpole.dartlane.analytics.AnalyticsEvents
import com.postpole.dartlane.billing.Entitlements
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Duration

class RemoveAdsConversionTest {
    @get:Rule val tmp = TemporaryFolder()
    private var harness: PromptHarness? = null

    @After fun tearDown() {
        harness?.close()
    }

    private fun owner() = PromptHarness(tmp.root, entitlements = Entitlements(ownsRemoveAds = true)).also { harness = it }

    @Test fun milestoneForARemoveAdsOwner_isACardAtR2_neverASheet() = runBlocking {
        val h = owner()
        h.ready()
        h.coordinator.onFirstClear(30)

        // R1: no sheet for this owner, and nothing is consumed.
        assertNull(h.coordinator.evaluate(RestPoint.CLEARED, h.coordinator.context()))
        assertEquals(1, h.store.state().pending.size)

        h.coordinator.onGameLeft()
        val shown = h.coordinator.evaluate(RestPoint.LEVELS, h.coordinator.context())
        assertEquals(ActivePrompt(PromptTrigger.CLEARS_MILESTONE, PromptSurface.CARD, RestPoint.LEVELS), shown)
        val event = h.events(AnalyticsEvents.PRO_PROMPT_SHOWN).single()
        assertEquals("clears_milestone", event["trigger"])
        assertEquals("card", event["surface"])
        assertEquals(0, h.events(AnalyticsEvents.PRO_PROMPT_SHOWN).count { it["surface"] == "sheet" })
    }

    @Test fun theConvertedCard_doesNotCountTowardTheSheetCap() = runBlocking {
        val h = owner()
        h.ready()
        h.coordinator.onFirstClear(30)
        h.coordinator.onGameLeft()
        h.coordinator.evaluate(RestPoint.LEVELS, h.coordinator.context())
        val state = h.store.state()
        assertNull(state.lastSheetAt)
        assertNotNull(state.lastCardAt)
        h.coordinator.onDismissed(DismissMethod.NOT_NOW)
        until { h.store.state().cardDismissals.isNotEmpty() }
        val dismissed = h.store.state()
        assertEquals(0, dismissed.sheetDismissals)
        assertEquals(1, dismissed.cardDismissals[PromptTrigger.CLEARS_MILESTONE])
    }

    @Test fun theConvertedCard_followsTheCardCaps() {
        val policy = ProPromptPolicy()
        val ctx = allowingContext(AccessLevel.REMOVE_ADS)
        val pending = listOf(pendingMilestone(NOON.minus(Duration.ofHours(1))))
        // Three sheet dismissals and a sheet shown a minute ago do not matter to a card.
        val sheetsExhausted = ProPromptState(
            sheetDismissals = 3,
            lastSheetAt = NOON.minusSeconds(60),
            pending = pending,
        )
        assertEquals(ProPromptAction.SHOW, policy.evaluate(RestPoint.LEVELS, ctx, sheetsExhausted, ProPromptConfig(), NOON).action)
        // A card shown 2 d 23 h ago blocks it, like any card.
        val cardRecently = ProPromptState(
            lastCardAt = NOON.minus(Duration.ofDays(3)).plusSeconds(60),
            pending = pending,
        )
        assertEquals(ProPromptAction.NONE, policy.evaluate(RestPoint.LEVELS, ctx, cardRecently, ProPromptConfig(), NOON).action)
        // The sheet minimum session (3) does not apply; session 2 is enough for a card.
        assertEquals(
            ProPromptAction.SHOW,
            policy.evaluate(RestPoint.LEVELS, ctx.copy(sessionNumber = 2, installDay = 0), ProPromptState(pending = pending), ProPromptConfig(), NOON).action,
        )
    }

    @Test fun removeAdsBoughtWhileASheetIsPending_convertsItToACard() = runBlocking {
        val h = PromptHarness(tmp.root).also { harness = it }
        h.ready()
        h.coordinator.onFirstClear(30)
        h.entitlements.value = Entitlements(ownsRemoveAds = true)
        assertNull(h.coordinator.evaluate(RestPoint.CLEARED, h.coordinator.context()))
        h.coordinator.onGameLeft()
        assertEquals(PromptSurface.CARD, h.coordinator.evaluate(RestPoint.LEVELS, h.coordinator.context())?.surface)
    }
}
