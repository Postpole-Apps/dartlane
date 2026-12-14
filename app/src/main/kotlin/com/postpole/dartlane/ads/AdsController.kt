package com.postpole.dartlane.ads

import com.postpole.dartlane.billing.Entitlements
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Puts together the [AdsState] from entitlements, Remote Config, consent, sessions and the stored
 * history, and answers the policy questions from it. Ad placements ask this class; they never
 * look at the pieces themselves.
 */
class AdsController(
    private val entitlements: StateFlow<Entitlements>,
    private val configSource: AdsConfigSource,
    private val consent: ConsentManager,
    val sessions: SessionTracker,
    private val store: AdsStore,
    val policy: AdsPolicy,
    scope: CoroutineScope,
) {
    private val foreground = MutableStateFlow(false)
    private val historyVersion = MutableStateFlow(0)

    val config: AdsConfig get() = configSource.config.value

    /** The player owns Remove ads or Pro. */
    val adsHidden: Boolean get() = entitlements.value.adsHidden

    /** Every change to anything the policy reads, as a fresh state. */
    val states: Flow<AdsState> = combine(
        configSource.config,
        entitlements,
        consent.state,
        foreground,
        historyVersion,
    ) { _, _, _, _, _ -> Unit }.map { state() }

    /** Whether the Levels banner may be shown right now. Goes false the moment Remove ads is owned. */
    val bannerAllowed: StateFlow<Boolean> = states
        .map { policy.bannerAllowed(it, BannerScreen.LEVELS) }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, false)

    suspend fun state(): AdsState {
        val history = store.history()
        val consentState = consent.state.value
        return AdsState(
            config = configSource.config.value,
            entitlements = entitlements.value,
            consentResolved = consentState.resolved,
            canRequestAds = consentState.canRequestAds,
            sessionNumber = sessions.sessionNumber,
            installDay = sessions.installDay,
            interstitialsThisSession = sessions.interstitialsThisSession,
            proPromptShownThisSession = sessions.proPromptShownThisSession,
            firstClearsSinceLastInterstitial = history.firstClearsSinceLastInterstitial,
            interstitialTimes = history.interstitialTimes,
            rewardTimes = history.rewardTimes,
            foreground = foreground.value,
        )
    }

    fun onForeground() {
        foreground.value = true
    }

    fun onBackground() {
        foreground.value = false
    }

    /** Call after anything persisted in [AdsStore] changed, so listeners re-read the state. */
    fun historyChanged() {
        historyVersion.value += 1
    }
}
