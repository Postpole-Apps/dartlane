package com.postpole.dartlane.ads

import android.app.Activity
import com.postpole.dartlane.analytics.Analytics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.time.Clock
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume

/**
 * The one interstitial: after a cleared level, never on app open or exit, mid-board or over a
 * dialog. It is preloaded when a clear happens and every rule but the count would pass, and shown
 * (if the policy still allows) as the player leaves the cleared card. Every failure just returns,
 * so the game is never held up by an ad.
 */
class InterstitialController(
    private val sdk: AdsSdk,
    private val ads: AdsController,
    private val store: AdsStore,
    private val clock: Clock,
    private val analytics: Analytics,
) {
    @Volatile private var loaded: LoadedInterstitial? = null
    @Volatile private var loading = false

    /** Throws the preloaded ad away as soon as ads are hidden (Remove ads bought mid-session). */
    fun start(scope: CoroutineScope) {
        scope.launch {
            ads.states.map { it.entitlements.adsHidden || !it.config.adsEnabled || !it.config.interstitialEnabled }
                .distinctUntilChanged()
                .collect { off -> if (off) discard() }
        }
    }

    fun discard() {
        loaded = null
    }

    /** A level was cleared: count a first clear, and preload if a later clear could show the ad. */
    suspend fun onLevelCleared(cleared: ClearedLevel) {
        try {
            if (cleared.firstClear) {
                store.recordFirstClear()
                ads.historyChanged()
            }
            val state = ads.state()
            if (loaded == null && !loading && ads.policy.interstitialPreloadAllowed(state, cleared)) {
                load(state.config.maxContentRating)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            analytics.recordNonFatal(e)
        }
    }

    /** Shows the preloaded ad if the policy allows. Returns after it is dismissed, on failure, or at once. */
    suspend fun showIfAllowed(activity: Activity, cleared: ClearedLevel) {
        try {
            val ad = loaded ?: return
            if (!ads.policy.interstitialAllowed(ads.state(), cleared)) return
            loaded = null
            val shown = suspendCancellableCoroutine { cont ->
                ad.show(activity, onDismissed = { cont.resume(true) }, onFailed = { cont.resume(false) })
            }
            if (shown) {
                ads.sessions.markInterstitialShown()
                store.recordInterstitialShown(clock.instant())
                ads.historyChanged()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            analytics.recordNonFatal(e)
        }
    }

    private fun load(maxRating: String) {
        loading = true
        sdk.loadInterstitial(maxRating) { ad ->
            loading = false
            // Don't keep an ad that arrived after ads became hidden.
            loaded = ad?.takeUnless { ads.adsHidden }
        }
    }
}
