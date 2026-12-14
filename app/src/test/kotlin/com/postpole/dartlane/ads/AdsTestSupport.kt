package com.postpole.dartlane.ads

import android.app.Activity
import com.postpole.dartlane.analytics.Analytics
import kotlinx.coroutines.cancel
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.CopyOnWriteArrayList

/** A clock the test can move. */
class MutableClock(start: Instant, private val zoneId: ZoneId = ZoneOffset.UTC) : Clock() {
    @Volatile var now: Instant = start
    override fun getZone(): ZoneId = zoneId
    override fun withZone(zone: ZoneId): Clock = MutableClock(now, zone)
    override fun instant(): Instant = now
}

val NOON: Instant = Instant.parse("2026-12-14T12:00:00Z")

fun policyAt(now: Instant = NOON, zone: ZoneId = ZoneOffset.UTC) = AdsPolicy(Clock.fixed(now, zone), zone)

/** A state in which an interstitial after level 10 is allowed; each test breaks exactly one rule. */
fun allowingState() = AdsState(
    consentResolved = true,
    canRequestAds = true,
    sessionNumber = 2,
    installDay = 3,
    firstClearsSinceLastInterstitial = 3,
    foreground = true,
)

val FIRST_CLEAR_10 = ClearedLevel(10, firstClear = true)

class RecordingAnalytics : Analytics {
    val events = CopyOnWriteArrayList<Pair<String, Map<String, Any>>>()
    val nonFatals = CopyOnWriteArrayList<Throwable>()
    override fun logEvent(name: String, params: Map<String, Any>) {
        events += name to params
    }
    override fun setUserProperty(name: String, value: String?) = Unit
    override fun logScreenView(screenName: String) = Unit
    override fun recordNonFatal(throwable: Throwable) {
        nonFatals += throwable
    }
}

class FakeAdsSdk : AdsSdk {
    @Volatile var initializeCalls = 0
    val interstitialLoads = CopyOnWriteArrayList<String>()
    val rewardedLoads = CopyOnWriteArrayList<String>()
    @Volatile var nextInterstitial: LoadedInterstitial? = null
    @Volatile var nextRewarded: LoadedRewarded? = null

    override fun initialize() {
        initializeCalls++
    }

    override fun loadInterstitial(maxRating: String, callback: (LoadedInterstitial?) -> Unit) {
        interstitialLoads += maxRating
        callback(nextInterstitial)
    }

    override fun loadRewarded(maxRating: String, callback: (LoadedRewarded?) -> Unit) {
        rewardedLoads += maxRating
        callback(nextRewarded)
    }
}

/** Plays out a rewarded ad: [earn] decides whether the earned-reward callback fires before the ad closes. */
class FakeRewarded(private val earn: Boolean, private val fail: Boolean = false) : LoadedRewarded {
    override fun show(activity: Activity, onEarned: () -> Unit, onDismissed: () -> Unit, onFailed: () -> Unit) {
        if (fail) {
            onFailed()
            return
        }
        if (earn) onEarned()
        onDismissed()
    }
}

class FakeConsentClient(
    override var status: ConsentStatus = ConsentStatus.NOT_REQUIRED,
    override var canRequestAds: Boolean = true,
    override var privacyOptionsRequired: Boolean = false,
) : ConsentClient {
    /** When true, [gather] answers at once; otherwise call [finishGather]. */
    var answerAtOnce = true
    var gatherError = false
    @Volatile var gatherCalls = 0
    private var pendingGather: ((Boolean) -> Unit)? = null

    override fun gather(activity: Activity, onDone: (error: Boolean) -> Unit) {
        gatherCalls++
        if (answerAtOnce) onDone(gatherError) else pendingGather = onDone
    }

    fun finishGather(error: Boolean = false) {
        pendingGather?.invoke(error)
        pendingGather = null
    }

    var privacyError = false
    override fun showPrivacyOptionsForm(activity: Activity, onDone: (error: Boolean) -> Unit) = onDone(privacyError)
}

/** All the ad pieces wired the way the app does, with fakes at the edges. Use [close] when done. */
class AdsHarness(
    dir: java.io.File,
    config: AdsConfig = AdsConfig(),
    entitlements: com.postpole.dartlane.billing.Entitlements = com.postpole.dartlane.billing.Entitlements(),
    val clock: MutableClock = MutableClock(NOON),
    consentClient: FakeConsentClient = FakeConsentClient(),
) {
    val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Unconfined)
    val dataStore = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(scope = scope) {
        java.io.File(dir, "ads.preferences_pb")
    }
    val sdk = FakeAdsSdk()
    val client = consentClient
    val analytics = RecordingAnalytics()
    val consent = ConsentManager(client, sdk, analytics)
    val sessions = SessionTracker(dataStore, clock)
    val store = AdsStore(dataStore)
    val configSource = StaticAdsConfigSource(config)
    val entitlements = kotlinx.coroutines.flow.MutableStateFlow(entitlements)
    val policy = AdsPolicy(clock, java.time.ZoneOffset.UTC)
    val ads = AdsController(this.entitlements, configSource, consent, sessions, store, policy, scope)

    fun close() = scope.cancel()
}

class FakeInterstitial : LoadedInterstitial {
    @Volatile var shown = 0
    override fun show(activity: Activity, onDismissed: () -> Unit, onFailed: () -> Unit) {
        shown++
        onDismissed()
    }
}
