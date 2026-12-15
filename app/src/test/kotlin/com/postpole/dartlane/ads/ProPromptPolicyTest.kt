package com.postpole.dartlane.ads

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration

class ProPromptPolicyTest {
    private val policy = ProPromptPolicy()
    private val now = NOON
    private val config = ProPromptConfig()
    private val recent = now.minus(Duration.ofHours(1))

    private fun eval(
        restPoint: RestPoint,
        ctx: PromptContext = allowingContext(),
        state: ProPromptState,
        cfg: ProPromptConfig = config,
    ) = policy.evaluate(restPoint, ctx, state, cfg, now)

    private val sheetState = ProPromptState(pending = listOf(pendingMilestone(recent)))
    private val cardState = ProPromptState(pending = listOf(pendingChapter(recent)))

    private fun ProPromptOutcome.assertIs(action: ProPromptAction) = assertEquals(action, this.action)

    @Test fun session1_isNeverPrompted() {
        eval(RestPoint.CLEARED, allowingContext().copy(sessionNumber = 1), sheetState).assertIs(ProPromptAction.NONE)
        eval(RestPoint.LEVELS, allowingContext().copy(sessionNumber = 1), cardState).assertIs(ProPromptAction.NONE)
    }

    @Test fun cardInSession2_shows_sheetInSession2_defers() {
        val session2 = allowingContext().copy(sessionNumber = 2)
        val card = eval(RestPoint.LEVELS, session2, cardState)
        assertEquals(ProPromptOutcome(ProPromptAction.SHOW, PromptTrigger.CHAPTER_COMPLETE, PromptSurface.CARD), card)
        eval(RestPoint.CLEARED, session2, sheetState).assertIs(ProPromptAction.DEFER)
        // Session 3 is the first one for a sheet.
        val sheet = eval(RestPoint.CLEARED, session2.copy(sessionNumber = 3), sheetState)
        assertEquals(ProPromptOutcome(ProPromptAction.SHOW, PromptTrigger.CLEARS_MILESTONE, PromptSurface.SHEET), sheet)
    }

    @Test fun sheetOnInstallDay0_defers_dayOneShows() {
        eval(RestPoint.CLEARED, allowingContext().copy(installDay = 0), sheetState).assertIs(ProPromptAction.DEFER)
        eval(RestPoint.CLEARED, allowingContext().copy(installDay = 1), sheetState).assertIs(ProPromptAction.SHOW)
    }

    @Test fun aSecondPromptInASession_isNone() {
        val shown = allowingContext().copy(proPromptShownThisSession = true)
        eval(RestPoint.CLEARED, shown, sheetState).assertIs(ProPromptAction.NONE)
        eval(RestPoint.LEVELS, shown, cardState).assertIs(ProPromptAction.NONE)
    }

    @Test fun sheetInterval_6d23h_none_7d_shows() {
        val almost = sheetState.copy(lastSheetAt = now.minus(Duration.ofDays(7)).plusSeconds(60))
        eval(RestPoint.CLEARED, state = almost).assertIs(ProPromptAction.NONE)
        eval(RestPoint.CLEARED, state = sheetState.copy(lastSheetAt = now.minus(Duration.ofDays(7))))
            .assertIs(ProPromptAction.SHOW)
    }

    @Test fun cardInterval_2d23h_none_3d_shows() {
        val almost = cardState.copy(lastCardAt = now.minus(Duration.ofDays(3)).plusSeconds(60))
        eval(RestPoint.LEVELS, state = almost).assertIs(ProPromptAction.NONE)
        eval(RestPoint.LEVELS, state = cardState.copy(lastCardAt = now.minus(Duration.ofDays(3))))
            .assertIs(ProPromptAction.SHOW)
    }

    @Test fun dismissedCardTrigger_13d_none_14d_shows() {
        val trigger = PromptTrigger.CHAPTER_COMPLETE
        val at13 = cardState.copy(
            cardDismissals = mapOf(trigger to 1),
            cardLastDismissedAt = mapOf(trigger to now.minus(Duration.ofDays(14)).plusSeconds(60)),
        )
        eval(RestPoint.LEVELS, state = at13).assertIs(ProPromptAction.NONE)
        val at14 = at13.copy(cardLastDismissedAt = mapOf(trigger to now.minus(Duration.ofDays(14))))
        eval(RestPoint.LEVELS, state = at14).assertIs(ProPromptAction.SHOW)
    }

    @Test fun threeSheetDismissals_noSheetEver() {
        val old = now.minus(Duration.ofDays(60))
        eval(RestPoint.CLEARED, state = sheetState.copy(sheetDismissals = 2, lastSheetAt = old)).assertIs(ProPromptAction.SHOW)
        eval(RestPoint.CLEARED, state = sheetState.copy(sheetDismissals = 3, lastSheetAt = old)).assertIs(ProPromptAction.NONE)
        eval(RestPoint.CLEARED, state = sheetState.copy(sheetDismissals = 4, lastSheetAt = old)).assertIs(ProPromptAction.NONE)
    }

    @Test fun threeDismissalsOfOneCard_thatCardNeverButTheOtherStill() {
        val old = now.minus(Duration.ofDays(60))
        val chapter = PromptTrigger.CHAPTER_COMPLETE
        val two = cardState.copy(cardDismissals = mapOf(chapter to 2), cardLastDismissedAt = mapOf(chapter to old))
        eval(RestPoint.LEVELS, state = two).assertIs(ProPromptAction.SHOW)
        val three = two.copy(cardDismissals = mapOf(chapter to 3))
        eval(RestPoint.LEVELS, state = three).assertIs(ProPromptAction.NONE)
        // The milestone card (Remove ads owner) is a different trigger and is not stopped by it.
        val both = three.copy(pending = three.pending + pendingMilestone(recent))
        val outcome = eval(RestPoint.LEVELS, allowingContext(AccessLevel.REMOVE_ADS), both)
        assertEquals(PromptTrigger.CLEARS_MILESTONE, outcome.trigger)
        outcome.assertIs(ProPromptAction.SHOW)
    }

    @Test fun hardGate_47h_defers_48h_shows() {
        val at47 = cardState.copy(lastHardGateAt = now.minus(Duration.ofHours(48)).plusSeconds(60))
        eval(RestPoint.LEVELS, state = at47).assertIs(ProPromptAction.DEFER)
        eval(RestPoint.LEVELS, state = cardState.copy(lastHardGateAt = now.minus(Duration.ofHours(48))))
            .assertIs(ProPromptAction.SHOW)
    }

    @Test fun pro_isNeverPrompted() {
        eval(RestPoint.CLEARED, allowingContext(AccessLevel.PRO), sheetState).assertIs(ProPromptAction.NONE)
        eval(RestPoint.LEVELS, allowingContext(AccessLevel.PRO), cardState).assertIs(ProPromptAction.NONE)
    }

    @Test fun killSwitch_isNone() {
        eval(RestPoint.CLEARED, state = sheetState, cfg = ProPromptConfig(enabled = false)).assertIs(ProPromptAction.NONE)
        eval(RestPoint.LEVELS, state = cardState, cfg = ProPromptConfig(enabled = false)).assertIs(ProPromptAction.NONE)
    }

    @Test fun overlayOpen_andAnEarlierInterstitial_defer() {
        eval(RestPoint.CLEARED, allowingContext().copy(overlayOpen = true), sheetState).assertIs(ProPromptAction.DEFER)
        eval(RestPoint.CLEARED, allowingContext().copy(interstitialShownThisSession = true), sheetState)
            .assertIs(ProPromptAction.DEFER)
    }

    @Test fun surfacesOnlyAtTheirOwnRestPoint() {
        eval(RestPoint.LEVELS, state = sheetState).assertIs(ProPromptAction.NONE)
        eval(RestPoint.CLEARED, state = cardState).assertIs(ProPromptAction.NONE)
    }

    @Test fun theMilestoneSheetHasPriorityOverAChapterCard() {
        val both = ProPromptState(pending = listOf(pendingChapter(recent), pendingMilestone(recent)))
        assertEquals(PromptTrigger.CLEARS_MILESTONE, eval(RestPoint.CLEARED, state = both).trigger)
        assertEquals(PromptTrigger.CHAPTER_COMPLETE, eval(RestPoint.LEVELS, state = both).trigger)
    }

    @Test fun nothingPending_isNone() {
        eval(RestPoint.CLEARED, state = ProPromptState()).assertIs(ProPromptAction.NONE)
    }
}
