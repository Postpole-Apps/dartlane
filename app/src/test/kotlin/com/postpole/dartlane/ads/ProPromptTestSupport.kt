package com.postpole.dartlane.ads

import com.postpole.dartlane.billing.Entitlements
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import java.io.File
import java.time.Duration
import java.time.Instant

/** Waits (bounded) for [condition], for writes that finish on another thread. */
suspend fun until(condition: suspend () -> Boolean) {
    kotlinx.coroutines.withTimeout(10_000) {
        while (!condition()) kotlinx.coroutines.delay(10)
    }
}

/** A [PromptContext] in which an automatic prompt is allowed; each test breaks exactly one rule. */
fun allowingContext(access: AccessLevel = AccessLevel.FREE) = PromptContext(
    access = access,
    sessionNumber = 3,
    installDay = 2,
)

fun pendingMilestone(firedAt: Instant) = PendingPrompt(PromptTrigger.CLEARS_MILESTONE, firedAt)

fun pendingChapter(firedAt: Instant, chapter: Int = 1) = PendingPrompt(PromptTrigger.CHAPTER_COMPLETE, firedAt, chapter)

/** The prompt pieces wired the way the app does, with a fake clock, fake price and a real DataStore. */
class PromptHarness(
    dir: File,
    proPrompt: ProPromptConfig = ProPromptConfig(),
    entitlements: Entitlements = Entitlements(),
    val clock: MutableClock = MutableClock(NOON),
    name: String = "prompt.preferences_pb",
) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    val dataStore = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(scope = scope) { File(dir, name) }
    val analytics = RecordingAnalytics()
    val sessions = SessionTracker(dataStore, clock)
    val store = ProPromptStore(dataStore)
    val configSource = StaticAdsConfigSource(AdsConfig(proPrompt = proPrompt))
    val entitlements = MutableStateFlow(entitlements)
    val coordinator = ProPromptCoordinator(
        store = store,
        sessions = sessions,
        configSource = configSource,
        entitlements = this.entitlements,
        price = flowOf("PRICE"),
        policy = ProPromptPolicy(),
        clock = clock,
        analytics = analytics,
        scope = scope,
    )

    /** Starts sessions until the session number is [n] (each [SessionTracker.onForeground] on a cold start is a new one). */
    suspend fun sessionNumber(n: Int) {
        while (sessions.sessionNumber < n) sessions.onForeground()
    }

    fun advance(by: Duration) {
        clock.now = clock.now.plus(by)
    }

    /** Session 3 on install day 2, so a sheet and a card are both allowed. */
    suspend fun ready() {
        sessions.onForeground()
        advance(Duration.ofDays(2))
        sessionNumber(3)
    }

    fun events(name: String): List<Map<String, Any>> = analytics.events.filter { it.first == name }.map { it.second }

    fun close() = scope.cancel()
}
