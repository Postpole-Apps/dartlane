package com.postpole.dartlane.ads

import android.app.Activity
import android.content.Context
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.postpole.dartlane.BuildConfig

/** A loaded interstitial. [show] reports exactly one of [onDismissed] or [onFailed]. */
interface LoadedInterstitial {
    fun show(activity: Activity, onDismissed: () -> Unit, onFailed: () -> Unit)
}

/** A loaded rewarded ad. [onEarned] is called only from the SDK's earned-reward callback. */
interface LoadedRewarded {
    fun show(activity: Activity, onEarned: () -> Unit, onDismissed: () -> Unit, onFailed: () -> Unit)
}

/** Thin seam over the Mobile Ads SDK so the policy, consent and controllers can be tested with a fake. */
interface AdsSdk {
    /** Starts the SDK (muted). Must only be called once consent allows ad requests. */
    fun initialize()

    /** [callback] gets null when the ad could not be loaded. */
    fun loadInterstitial(maxRating: String, callback: (LoadedInterstitial?) -> Unit)

    fun loadRewarded(maxRating: String, callback: (LoadedRewarded?) -> Unit)
}

class GoogleAdsSdk(private val context: Context) : AdsSdk {

    override fun initialize() {
        MobileAds.setAppMuted(true)
        MobileAds.setAppVolume(0f)
        MobileAds.setRequestConfiguration(AdRequestFactory.requestConfiguration(AdsConfig.RATING_PG))
        MobileAds.initialize(context.applicationContext)
    }

    override fun loadInterstitial(maxRating: String, callback: (LoadedInterstitial?) -> Unit) {
        MobileAds.setRequestConfiguration(AdRequestFactory.requestConfiguration(maxRating))
        InterstitialAd.load(
            context.applicationContext,
            BuildConfig.AD_UNIT_INTERSTITIAL_CLEARED,
            AdRequestFactory.build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    callback(
                        object : LoadedInterstitial {
                            override fun show(activity: Activity, onDismissed: () -> Unit, onFailed: () -> Unit) {
                                ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                                    override fun onAdDismissedFullScreenContent() = onDismissed()
                                    override fun onAdFailedToShowFullScreenContent(error: AdError) = onFailed()
                                }
                                ad.show(activity)
                            }
                        },
                    )
                }

                override fun onAdFailedToLoad(error: LoadAdError) = callback(null)
            },
        )
    }

    override fun loadRewarded(maxRating: String, callback: (LoadedRewarded?) -> Unit) {
        MobileAds.setRequestConfiguration(AdRequestFactory.requestConfiguration(maxRating))
        RewardedAd.load(
            context.applicationContext,
            BuildConfig.AD_UNIT_REWARDED_HINT,
            AdRequestFactory.build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    callback(
                        object : LoadedRewarded {
                            override fun show(
                                activity: Activity,
                                onEarned: () -> Unit,
                                onDismissed: () -> Unit,
                                onFailed: () -> Unit,
                            ) {
                                ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                                    override fun onAdDismissedFullScreenContent() = onDismissed()
                                    override fun onAdFailedToShowFullScreenContent(error: AdError) = onFailed()
                                }
                                ad.show(activity) { onEarned() }
                            }
                        },
                    )
                }

                override fun onAdFailedToLoad(error: LoadAdError) = callback(null)
            },
        )
    }
}
