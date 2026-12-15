package com.postpole.dartlane.ads

import com.postpole.dartlane.analytics.Analytics
import com.postpole.dartlane.analytics.AnalyticsEvents
import com.postpole.dartlane.analytics.AnalyticsParams
import com.postpole.dartlane.billing.Entitlements
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.util.concurrent.atomic.AtomicBoolean

/** A prompt that is on screen now. */
data class ActivePrompt(val trigger: PromptTrigger, val surface: PromptSurface, val restPoint: RestPoint)

/** What the game and Pro screens tell the prompts. [NoProPromptSignals] does nothing. */
interface ProPromptSignals {
    /** A level was cleared for the first time; [totalFirstClears] counts main and Expert (never logged). */
    suspend fun onFirstClear(totalFirstClears: Int)

    /** A main-track [chapter] became fully cleared. */
    suspend fun onChapterComplete(chapter: Int)

    /** A hard gate (`theme_locked`, `expert_locked`) opened the Pro screen. It is not an automatic prompt. */
    suspend fun onHardGateShown()

    /** The game screen was left, so the next Levels screen is a rest point (R2). */
    fun onGameLeft()
}

object NoProPromptSignals : ProPromptSignals {
    override suspend fun onFirstClear(totalFirstClears: Int) = Unit
    override suspend fun onChapterComplete(chapter: Int) = Unit
    override suspend fun onHardGateShown() = Unit
    override fun onGameLeft() = Unit
}

/**
 * The one place automatic Pro prompts are decided. Triggers are recorded here; a prompt is only
 * ever evaluated at a rest point ([evaluate] / [promptFor]), never on its own.
 */
class ProPromptCoordinator(
    private val store: ProPromptStore,
    private val sessions: SessionTracker,
    private val configSource: AdsConfigSource,
    private val entitlements: StateFlow<Entitlements>,
    price: Flow<String?>,
    private val policy: ProPromptPolicy,
    private val clock: Clock,
    private val analytics: Analytics,
    private val scope: CoroutineScope,
) : ProPromptSignals {
    private val lock = Mutex()
    private val _active = MutableStateFlow<ActivePrompt?>(null)

    /** The prompt on screen now, or null. */
    val active: StateFlow<ActivePrompt?> = _active.asStateFlow()

    /** Play's `formattedPrice` of Pro, null while it loads. */
    val price: StateFlow<String?> = price.stateIn(scope, SharingStarted.Eagerly, null)

    private val returnedFromGame = AtomicBoolean(false)
    private val ctaTaken = AtomicBoolean(false)

    /** Clears every pending prompt as soon as Pro is owned. */
    fun start() {
        scope.launch {
            entitlements.map { it.ownsPro }.distinctUntilChanged().collect { pro ->
                if (pro) {
                    lock.withLock {
                        store.clearPending()
                        _active.value = null
                    }
                }
            }
        }
    }

    private val config: ProPromptConfig get() = configSource.config.value.proPrompt

    override suspend fun onFirstClear(totalFirstClears: Int) {
        if (entitlements.value.ownsPro) return
        if (totalFirstClears < config.clearsThreshold) return
        lock.withLock { store.fireClearsMilestone(clock.instant()) }
    }

    override suspend fun onChapterComplete(chapter: Int) {
        if (entitlements.value.ownsPro) return
        lock.withLock { store.fireChapterComplete(chapter, clock.instant()) }
    }

    override suspend fun onHardGateShown() {
        lock.withLock { store.recordHardGate(clock.instant()) }
    }

    override fun onGameLeft() {
        returnedFromGame.set(true)
    }

    /** The context for a rest point, read from the session tracker and the entitlements. */
    fun context(overlayOpen: Boolean = false): PromptContext = PromptContext(
        access = entitlements.value.accessLevel(),
        sessionNumber = sessions.sessionNumber,
        installDay = sessions.installDay,
        interstitialShownThisSession = sessions.interstitialShownThisSession,
        proPromptShownThisSession = sessions.proPromptShownThisSession,
        overlayOpen = overlayOpen,
    )

    /**
     * Starts an evaluation at [restPoint] and returns the live [active] prompt. At [RestPoint.LEVELS]
     * nothing happens unless a game was left since the last evaluation.
     */
    fun promptFor(restPoint: RestPoint, ctx: PromptContext): StateFlow<ActivePrompt?> {
        scope.launch { evaluate(restPoint, ctx) }
        return active
    }

    /** Evaluates the policy at [restPoint]; a SHOW is recorded and returned, anything else returns null. */
    suspend fun evaluate(restPoint: RestPoint, ctx: PromptContext): ActivePrompt? = lock.withLock {
        if (restPoint == RestPoint.CLEARED) ctaTaken.set(false)
        if (restPoint == RestPoint.LEVELS && !returnedFromGame.getAndSet(false)) return@withLock null
        // A card from an earlier visit to Levels is not a prompt in progress.
        if (_active.value?.surface == PromptSurface.CARD) _active.value = null
        if (_active.value != null) return@withLock null
        val now = clock.instant()
        var outcome = policy.evaluate(restPoint, ctx, store.state(), config, now)
        if (outcome.action == ProPromptAction.DROP) {
            store.dropExpired(now, ProPromptPolicy.PENDING_TTL)
            outcome = policy.evaluate(restPoint, ctx, store.state(), config, now)
        }
        val trigger = outcome.trigger
        val surface = outcome.surface
        if (outcome.action != ProPromptAction.SHOW || trigger == null || surface == null) return@withLock null
        store.removePending(trigger)
        store.recordShown(surface, now)
        sessions.markProPromptShown()
        analytics.logEvent(AnalyticsEvents.PRO_PROMPT_SHOWN, params(trigger, surface))
        ActivePrompt(trigger, surface, restPoint).also { _active.value = it }
    }

    /** Suspends until the prompt that is showing is closed (dismissed, or its button was tapped). */
    suspend fun awaitClosed() {
        _active.first { it == null }
    }

    fun onDismissed(method: DismissMethod) {
        val prompt = _active.value ?: return
        _active.value = null
        analytics.logEvent(
            AnalyticsEvents.PRO_PROMPT_DISMISSED,
            params(prompt.trigger, prompt.surface) + (AnalyticsParams.METHOD to method.code),
        )
        scope.launch { lock.withLock { store.recordDismissed(prompt.trigger, prompt.surface, clock.instant()) } }
    }

    /** The button was tapped; the caller opens the Pro screen with `auto_<trigger>`. */
    fun onCta() {
        val prompt = _active.value ?: return
        // Set first: whoever waits for the sheet to close reads this as soon as the sheet is gone.
        ctaTaken.set(true)
        _active.value = null
        analytics.logEvent(AnalyticsEvents.PRO_PROMPT_CTA_TAP, params(prompt.trigger, prompt.surface))
    }

    /** True once after [onCta]: the screen that waited for the sheet opens Pro instead of navigating on. */
    fun consumeCta(): Boolean = ctaTaken.getAndSet(false)

    /**
     * The screen that shows [surface] (Levels for cards, the game for sheets) is gone: a prompt left
     * on it goes away without counting as dismissed.
     */
    fun onSurfaceHidden(surface: PromptSurface) {
        if (_active.value?.surface == surface) _active.value = null
    }

    private fun params(trigger: PromptTrigger, surface: PromptSurface): Map<String, Any> = mapOf(
        AnalyticsParams.TRIGGER to trigger.code,
        AnalyticsParams.SURFACE to surface.code,
    )
}
