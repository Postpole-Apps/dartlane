package com.postpole.dartlane.ads

import com.postpole.dartlane.billing.Entitlements
import java.time.Duration
import java.time.Instant

/** The two rest points: R1 is the cleared card as the player leaves it, R2 is the Levels screen on return from a game. */
enum class RestPoint { CLEARED, LEVELS }

/** What the automatic prompt is about. [code] is the `trigger` analytics value. */
enum class PromptTrigger(val code: String) {
    CLEARS_MILESTONE("clears_milestone"),
    CHAPTER_COMPLETE("chapter_complete"),
    ;

    /** The Pro screen trigger this prompt's button opens. */
    val proScreenTrigger: String get() = "auto_$code"

    companion object {
        fun fromCode(code: String?): PromptTrigger? = entries.firstOrNull { it.code == code }
    }
}

/** How a prompt is drawn. [code] is the `surface` analytics value. */
enum class PromptSurface(val code: String) { SHEET("sheet"), CARD("card") }

/** How a prompt was closed. [code] is the `method` analytics value. */
enum class DismissMethod(val code: String) { CLOSE("close"), NOT_NOW("not_now"), SWIPE("swipe") }

enum class AccessLevel { FREE, REMOVE_ADS, PRO }

fun Entitlements.accessLevel(): AccessLevel = when {
    ownsPro -> AccessLevel.PRO
    ownsRemoveAds -> AccessLevel.REMOVE_ADS
    else -> AccessLevel.FREE
}

/** What the policy knows about the moment. Plain data so tests can fill it in. */
data class PromptContext(
    val access: AccessLevel = AccessLevel.FREE,
    val sessionNumber: Int = 0,
    /** Local days since the first launch. */
    val installDay: Int = 0,
    val interstitialShownThisSession: Boolean = false,
    val proPromptShownThisSession: Boolean = false,
    /** A dialog or sheet is open over the screen. */
    val overlayOpen: Boolean = false,
)

/** A trigger that fired and is waiting for an allowed rest point. [chapter] is 0 for `clears_milestone`. */
data class PendingPrompt(val trigger: PromptTrigger, val firedAt: Instant, val chapter: Int = 0)

/** Everything persisted about automatic prompts (see [ProPromptStore]). */
data class ProPromptState(
    val lastSheetAt: Instant? = null,
    val lastCardAt: Instant? = null,
    val sheetDismissals: Int = 0,
    val cardDismissals: Map<PromptTrigger, Int> = emptyMap(),
    val cardLastDismissedAt: Map<PromptTrigger, Instant> = emptyMap(),
    val lastHardGateAt: Instant? = null,
    val clearsMilestoneDone: Boolean = false,
    val pending: List<PendingPrompt> = emptyList(),
)

enum class ProPromptAction { SHOW, DEFER, NONE, DROP }

data class ProPromptOutcome(
    val action: ProPromptAction,
    val trigger: PromptTrigger? = null,
    val surface: PromptSurface? = null,
) {
    companion object {
        val NONE = ProPromptOutcome(ProPromptAction.NONE)
    }
}

/**
 * The one policy for the automatic Pro prompts. Pure: everything comes in as arguments. A prompt
 * that is not shown stays pending (the caller removes it only on SHOW and DROP).
 */
class ProPromptPolicy {

    fun evaluate(
        restPoint: RestPoint,
        ctx: PromptContext,
        state: ProPromptState,
        config: ProPromptConfig,
        now: Instant,
    ): ProPromptOutcome {
        if (!config.enabled || ctx.access == AccessLevel.PRO) return ProPromptOutcome.NONE
        val expired = state.pending.firstOrNull { Duration.between(it.firedAt, now) > PENDING_TTL }
        if (expired != null) return ProPromptOutcome(ProPromptAction.DROP, expired.trigger)
        if (state.pending.isEmpty()) return ProPromptOutcome.NONE
        // Session gates, in the order the studio rules list them.
        if (ctx.sessionNumber <= 1) return ProPromptOutcome.NONE
        if (ctx.proPromptShownThisSession) return ProPromptOutcome.NONE
        if (ctx.overlayOpen) return ProPromptOutcome(ProPromptAction.DEFER)
        if (ctx.interstitialShownThisSession) return ProPromptOutcome(ProPromptAction.DEFER)
        if (within(state.lastHardGateAt, HARD_GATE_QUIET, now)) return ProPromptOutcome(ProPromptAction.DEFER)

        var result = ProPromptOutcome.NONE
        // The milestone sheet has priority over a chapter card.
        for (pending in state.pending.sortedBy { it.trigger.ordinal }) {
            val outcome = candidate(pending.trigger, restPoint, ctx, state, config, now)
            if (outcome.action == ProPromptAction.SHOW) return outcome
            if (outcome.action == ProPromptAction.DEFER) result = outcome
        }
        return result
    }

    /** How [trigger] is drawn for this player: a milestone is a sheet unless Remove ads is owned. */
    fun surfaceFor(trigger: PromptTrigger, access: AccessLevel): PromptSurface = when {
        trigger == PromptTrigger.CLEARS_MILESTONE && access == AccessLevel.FREE -> PromptSurface.SHEET
        else -> PromptSurface.CARD
    }

    private fun candidate(
        trigger: PromptTrigger,
        restPoint: RestPoint,
        ctx: PromptContext,
        state: ProPromptState,
        config: ProPromptConfig,
        now: Instant,
    ): ProPromptOutcome {
        val surface = surfaceFor(trigger, ctx.access)
        val wantedRestPoint = if (surface == PromptSurface.SHEET) RestPoint.CLEARED else RestPoint.LEVELS
        if (restPoint != wantedRestPoint) return ProPromptOutcome.NONE
        val show = ProPromptOutcome(ProPromptAction.SHOW, trigger, surface)
        val defer = ProPromptOutcome(ProPromptAction.DEFER, trigger, surface)
        return when (surface) {
            PromptSurface.SHEET -> when {
                ctx.sessionNumber < config.sheetMinSession || ctx.installDay < SHEET_MIN_INSTALL_DAY -> defer
                state.sheetDismissals >= MAX_DISMISSALS -> ProPromptOutcome.NONE
                within(state.lastSheetAt, SHEET_INTERVAL, now) -> ProPromptOutcome.NONE
                else -> show
            }
            PromptSurface.CARD -> when {
                (state.cardDismissals[trigger] ?: 0) >= MAX_DISMISSALS -> ProPromptOutcome.NONE
                within(state.lastCardAt, CARD_INTERVAL, now) -> ProPromptOutcome.NONE
                within(state.cardLastDismissedAt[trigger], CARD_RESHOW_INTERVAL, now) -> ProPromptOutcome.NONE
                else -> show
            }
        }
    }

    /** True when [last] is less than [span] before [now]; exactly [span] later it has passed. */
    private fun within(last: Instant?, span: Duration, now: Instant): Boolean =
        last != null && Duration.between(last, now) < span

    companion object {
        val PENDING_TTL: Duration = Duration.ofDays(7)
        val HARD_GATE_QUIET: Duration = Duration.ofHours(48)
        val SHEET_INTERVAL: Duration = Duration.ofDays(7)
        val CARD_INTERVAL: Duration = Duration.ofDays(3)
        val CARD_RESHOW_INTERVAL: Duration = Duration.ofDays(14)
        const val MAX_DISMISSALS = 3
        const val SHEET_MIN_INSTALL_DAY = 1
    }
}
