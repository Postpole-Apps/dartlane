package com.postpole.dartlane

import android.app.Application
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.postpole.dartlane.ads.AdsConfigSource
import com.postpole.dartlane.ads.AdsController
import com.postpole.dartlane.ads.InterstitialController
import com.postpole.dartlane.ads.ProPromptCoordinator
import com.postpole.dartlane.ads.RewardedHintController
import com.postpole.dartlane.ads.SessionTracker
import com.postpole.dartlane.analytics.Analytics
import com.postpole.dartlane.analytics.AnalyticsEvents
import com.postpole.dartlane.billing.BillingRepository
import dagger.hilt.android.HiltAndroidApp
import com.postpole.dartlane.analytics.safeScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

@HiltAndroidApp
class DartlaneApp : Application() {
    @Inject lateinit var billing: BillingRepository
    @Inject lateinit var analytics: Analytics
    @Inject lateinit var dataStore: DataStore<Preferences>
    @Inject lateinit var ads: AdsController
    @Inject lateinit var sessions: SessionTracker
    @Inject lateinit var interstitial: InterstitialController
    @Inject lateinit var rewarded: RewardedHintController
    @Inject lateinit var adsConfig: AdsConfigSource
    @Inject lateinit var proPrompts: ProPromptCoordinator

    override fun onCreate() {
        super.onCreate()
        billing.start()
        logLaunch()
        // Ad SDK calls need the main thread. Nothing here starts the SDK: that waits for consent.
        val main = safeScope(analytics, Dispatchers.Main.immediate)
        interstitial.start(main)
        rewarded.start(main)
        proPrompts.start()
        adsConfig.refresh()
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    billing.onForeground()
                    ads.onForeground()
                    main.launch {
                        sessions.onForeground()
                        ads.historyChanged()
                    }
                }

                override fun onStop(owner: LifecycleOwner) {
                    ads.onBackground()
                    sessions.onBackground()
                }
            },
        )
    }

    private fun logLaunch() {
        logLaunch(analytics, dataStore, safeScope(analytics))
    }
}

/** Logs `app_open` immediately and `first_launch` (once per install) in [scope]. */
internal fun logLaunch(analytics: Analytics, dataStore: DataStore<Preferences>, scope: CoroutineScope) {
    analytics.logEvent(AnalyticsEvents.APP_OPEN)
    scope.launch { logFirstLaunch(analytics, dataStore) }
}

private val LAUNCHED_BEFORE = booleanPreferencesKey("launched_before")

/**
 * Logs `first_launch` once per install. A DataStore failure is recorded as one non-fatal and
 * only skips the event; cancellation is propagated.
 */
internal suspend fun logFirstLaunch(analytics: Analytics, dataStore: DataStore<Preferences>) {
    var first = false
    try {
        dataStore.edit {
            if (it[LAUNCHED_BEFORE] != true) {
                first = true
                it[LAUNCHED_BEFORE] = true
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        analytics.recordNonFatal(e)
        return
    }
    if (first) analytics.logEvent(AnalyticsEvents.FIRST_LAUNCH)
}
