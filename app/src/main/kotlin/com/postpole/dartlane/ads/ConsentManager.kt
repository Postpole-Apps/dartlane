package com.postpole.dartlane.ads

import android.app.Activity
import com.google.android.ump.ConsentDebugSettings
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.postpole.dartlane.BuildConfig
import com.postpole.dartlane.analytics.Analytics
import com.postpole.dartlane.analytics.AnalyticsEvents
import com.postpole.dartlane.analytics.AnalyticsParams
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/** What the consent form answered. */
enum class ConsentStatus { NOT_REQUIRED, REQUIRED, OBTAINED, UNKNOWN }

/** Value of the `status` parameter of `ads_consent_result`. */
enum class ConsentResult(val analyticsName: String) {
    OBTAINED("obtained"),
    NOT_REQUIRED("not_required"),
    REQUIRED_NOT_OBTAINED("required_not_obtained"),
    ERROR("error"),
}

/** Thin seam over the User Messaging Platform so the gate can be unit tested. */
interface ConsentClient {
    val status: ConsentStatus
    val canRequestAds: Boolean
    val privacyOptionsRequired: Boolean

    /** `requestConsentInfoUpdate`, then `loadAndShowConsentFormIfRequired`. [onDone] gets true on error. */
    fun gather(activity: Activity, onDone: (error: Boolean) -> Unit)

    fun showPrivacyOptionsForm(activity: Activity, onDone: (error: Boolean) -> Unit)
}

/** Where consent stands. Ads are only possible when it is [resolved] and [canRequestAds]. */
data class ConsentState(
    val resolved: Boolean = false,
    val canRequestAds: Boolean = false,
    val privacyOptionsRequired: Boolean = false,
)

/**
 * Runs the consent flow on the first activity resume of each process and starts the ads SDK only
 * once the platform says ads may be requested (exactly once per process).
 */
class ConsentManager(
    private val client: ConsentClient,
    private val sdk: AdsSdk,
    private val analytics: Analytics,
) {
    private val gathering = AtomicBoolean(false)
    private val sdkStarted = AtomicBoolean(false)

    @Volatile private var resolved = false

    @Volatile private var failed = false

    private val _state = MutableStateFlow(ConsentState())
    val state: StateFlow<ConsentState> = _state.asStateFlow()

    /** Call from every activity resume; only the first one in a process does anything. */
    fun onActivityResumed(activity: Activity) {
        if (!gathering.compareAndSet(false, true)) return
        client.gather(activity) { error -> resolve(error) }
    }

    fun showPrivacyOptions(activity: Activity) {
        client.showPrivacyOptionsForm(activity) { error ->
            if (!error) failed = false
            refreshState()
        }
    }

    private fun resolve(error: Boolean) {
        val result = when {
            error -> ConsentResult.ERROR
            client.status == ConsentStatus.OBTAINED -> ConsentResult.OBTAINED
            client.status == ConsentStatus.NOT_REQUIRED -> ConsentResult.NOT_REQUIRED
            client.canRequestAds -> ConsentResult.NOT_REQUIRED
            else -> ConsentResult.REQUIRED_NOT_OBTAINED
        }
        // After an error there are no ads until the privacy options form succeeds, whatever an
        // earlier session cached.
        failed = error
        resolved = true
        refreshState()
        analytics.logEvent(AnalyticsEvents.ADS_CONSENT_RESULT, mapOf(AnalyticsParams.STATUS to result.analyticsName))
    }

    private fun refreshState() {
        val can = client.canRequestAds && !failed
        if (can && sdkStarted.compareAndSet(false, true)) sdk.initialize()
        _state.value = ConsentState(
            resolved = resolved,
            canRequestAds = can,
            privacyOptionsRequired = client.privacyOptionsRequired,
        )
    }
}

/** The real User Messaging Platform. */
class UmpConsentClient(private val context: android.content.Context) : ConsentClient {
    private val info: ConsentInformation get() = UserMessagingPlatform.getConsentInformation(context)

    override val status: ConsentStatus
        get() = when (info.consentStatus) {
            ConsentInformation.ConsentStatus.NOT_REQUIRED -> ConsentStatus.NOT_REQUIRED
            ConsentInformation.ConsentStatus.REQUIRED -> ConsentStatus.REQUIRED
            ConsentInformation.ConsentStatus.OBTAINED -> ConsentStatus.OBTAINED
            else -> ConsentStatus.UNKNOWN
        }

    override val canRequestAds: Boolean get() = info.canRequestAds()

    override val privacyOptionsRequired: Boolean
        get() = info.privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    override fun gather(activity: Activity, onDone: (error: Boolean) -> Unit) {
        val params = ConsentRequestParameters.Builder().apply {
            // Debug only; never commit a test-device hash.
            if (BuildConfig.DEBUG && BuildConfig.UMP_DEBUG_GEOGRAPHY == "EEA") {
                setConsentDebugSettings(
                    ConsentDebugSettings.Builder(activity)
                        .setDebugGeography(ConsentDebugSettings.DebugGeography.DEBUG_GEOGRAPHY_EEA)
                        .build(),
                )
            }
        }.build()
        info.requestConsentInfoUpdate(
            activity,
            params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError -> onDone(formError != null) }
            },
            { onDone(true) },
        )
    }

    override fun showPrivacyOptionsForm(activity: Activity, onDone: (error: Boolean) -> Unit) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError -> onDone(formError != null) }
    }
}
