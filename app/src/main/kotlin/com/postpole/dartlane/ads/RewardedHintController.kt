package com.postpole.dartlane.ads

import android.app.Activity
import com.postpole.dartlane.analytics.Analytics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.time.Clock
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume

/** What the game needs from the optional rewarded hint. */
interface RewardedHints {
    /** True when the offer may be shown: the policy allows it and an ad is loaded. */
    val available: Flow<Boolean>

    /** Plays the ad. True only if the reward was earned; closing early gives nothing. */
    suspend fun show(activity: Activity): Boolean
}

/** Used where no ads exist (and by default in tests): never offers anything. */
object NoRewardedHints : RewardedHints {
    override val available: Flow<Boolean> = MutableStateFlow(false)
    override suspend fun show(activity: Activity): Boolean = false
}

/**
 * Keeps one rewarded ad loaded while [AdsPolicy.rewardedAllowed] says yes (off by default through
 * Remote Config) and plays it on request. Only the SDK's earned-reward callback counts as a reward.
 */
class RewardedHintController(
    private val sdk: AdsSdk,
    private val ads: AdsController,
    private val store: AdsStore,
    private val clock: Clock,
    private val analytics: Analytics,
) : RewardedHints {
    private val allowed = MutableStateFlow(false)
    private val isLoaded = MutableStateFlow(false)
    @Volatile private var ad: LoadedRewarded? = null
    @Volatile private var loading = false

    private val _available = MutableStateFlow(false)
    override val available: StateFlow<Boolean> = _available.asStateFlow()

    /** Follows the policy: loads when allowed, drops the ad when not (for example Remove ads bought). */
    fun start(scope: CoroutineScope) {
        scope.launch {
            ads.states.map { ads.policy.rewardedAllowed(it) to it.config.maxContentRating }
                .distinctUntilChanged()
                .collect { (ok, rating) ->
                    allowed.value = ok
                    if (!ok) {
                        ad = null
                        isLoaded.value = false
                    } else if (ad == null && !loading) {
                        load(rating)
                    }
                    publish()
                }
        }
    }

    override suspend fun show(activity: Activity): Boolean {
        try {
            val loadedAd = ad ?: return false
            if (!ads.policy.rewardedAllowed(ads.state())) return false
            ad = null
            isLoaded.value = false
            publish()
            var earned = false
            suspendCancellableCoroutine { cont ->
                loadedAd.show(
                    activity,
                    onEarned = { earned = true },
                    onDismissed = { cont.resume(Unit) },
                    onFailed = { cont.resume(Unit) },
                )
            }
            if (earned) {
                store.recordReward(clock.instant())
                ads.historyChanged()
            }
            // The policy flow only reacts to changes, so ask for the next ad here.
            if (allowed.value && ad == null && !loading) load(ads.config.maxContentRating)
            return earned
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            analytics.recordNonFatal(e)
            return false
        }
    }

    private fun load(maxRating: String) {
        loading = true
        sdk.loadRewarded(maxRating) { loadedAd ->
            loading = false
            if (allowed.value && loadedAd != null) {
                ad = loadedAd
                isLoaded.value = true
            }
            publish()
        }
    }

    private fun publish() {
        _available.value = allowed.value && isLoaded.value
    }
}
