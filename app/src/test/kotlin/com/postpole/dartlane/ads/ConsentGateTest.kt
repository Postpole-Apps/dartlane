package com.postpole.dartlane.ads

import android.app.Activity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ConsentGateTest {
    @get:Rule val tmp = TemporaryFolder()
    private val activity: Activity = Robolectric.buildActivity(Activity::class.java).get()
    private var harness: AdsHarness? = null

    @After fun tearDown() {
        harness?.close()
    }

    private fun harness(client: FakeConsentClient): AdsHarness = AdsHarness(tmp.root, consentClient = client).also { harness = it }

    private fun statuses(h: AdsHarness) =
        h.analytics.events.filter { it.first == "ads_consent_result" }.map { it.second["status"] }

    @Test fun sdkIsNotInitialisedBeforeTheConsentAnswer() {
        val client = FakeConsentClient(canRequestAds = true).apply { answerAtOnce = false }
        val h = harness(client)
        h.consent.onActivityResumed(activity)
        assertEquals(0, h.sdk.initializeCalls)
        assertFalse(h.consent.state.value.resolved)
        client.finishGather()
        assertEquals(1, h.sdk.initializeCalls)
        assertTrue(h.consent.state.value.canRequestAds)
    }

    @Test fun sdkIsNotInitialisedWhileCanRequestAdsIsFalse() {
        val client = FakeConsentClient(status = ConsentStatus.REQUIRED, canRequestAds = false)
        val h = harness(client)
        h.consent.onActivityResumed(activity)
        assertEquals(0, h.sdk.initializeCalls)
        assertTrue(h.consent.state.value.resolved)
        assertFalse(h.consent.state.value.canRequestAds)
        assertEquals(listOf<Any?>("required_not_obtained"), statuses(h))
    }

    @Test fun sdkIsInitialisedExactlyOnce_acrossResumesAndPrivacyChanges() {
        val client = FakeConsentClient(status = ConsentStatus.REQUIRED, canRequestAds = false, privacyOptionsRequired = true)
        val h = harness(client)
        h.consent.onActivityResumed(activity)
        assertEquals(0, h.sdk.initializeCalls)
        // The player then agrees through the privacy options form.
        client.status = ConsentStatus.OBTAINED
        client.canRequestAds = true
        h.consent.showPrivacyOptions(activity)
        assertEquals(1, h.sdk.initializeCalls)
        h.consent.showPrivacyOptions(activity)
        h.consent.onActivityResumed(activity)
        h.consent.onActivityResumed(activity)
        assertEquals(1, h.sdk.initializeCalls)
        assertEquals(1, client.gatherCalls)
        assertTrue(h.consent.state.value.privacyOptionsRequired)
    }

    @Test fun onlyTheFirstResumeGathersConsent() {
        val client = FakeConsentClient()
        val h = harness(client)
        repeat(3) { h.consent.onActivityResumed(activity) }
        assertEquals(1, client.gatherCalls)
        assertEquals(1, h.sdk.initializeCalls)
        assertEquals(listOf<Any?>("not_required"), statuses(h))
    }

    @Test fun obtained_isLoggedOnce() {
        val h = harness(FakeConsentClient(status = ConsentStatus.OBTAINED, canRequestAds = true))
        h.consent.onActivityResumed(activity)
        assertEquals(listOf<Any?>("obtained"), statuses(h))
    }

    @Test fun formError_noAds_loggedOnce_andNothingCrashes() {
        // Even if an earlier session cached "can request", an error means no ads this process.
        val client = FakeConsentClient(canRequestAds = true).apply { gatherError = true }
        val h = harness(client)
        h.consent.onActivityResumed(activity)
        assertEquals(0, h.sdk.initializeCalls)
        assertTrue(h.consent.state.value.resolved)
        assertFalse(h.consent.state.value.canRequestAds)
        assertEquals(listOf<Any?>("error"), statuses(h))
        h.consent.onActivityResumed(activity)
        assertEquals(listOf<Any?>("error"), statuses(h))
    }
}
