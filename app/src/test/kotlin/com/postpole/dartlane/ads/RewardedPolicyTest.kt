package com.postpole.dartlane.ads

import android.app.Activity
import com.postpole.dartlane.billing.Entitlements
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
class RewardedPolicyTest {
    @get:Rule val tmp = TemporaryFolder()
    private val policy = policyAt()
    private val activity: Activity = Robolectric.buildActivity(Activity::class.java).get()
    private var harness: AdsHarness? = null

    @After fun tearDown() {
        harness?.close()
    }

    private fun on(limit: Int = 1) = allowingState().copy(config = AdsConfig(rewardedEnabled = true, rewardedDailyLimit = limit))

    @Test fun rcDefault_neverOffers() {
        assertFalse(policy.rewardedAllowed(allowingState()))
        assertFalse(AdsConfig().rewardedEnabled)
    }

    @Test fun enabled_allowedUntilTheDailyLimit() {
        assertTrue(policy.rewardedAllowed(on(limit = 1)))
        val one = on(limit = 1).copy(rewardTimes = listOf(NOON.minusSeconds(3_600)))
        assertFalse(policy.rewardedAllowed(one))
        val twoOfThree = on(limit = 3).copy(rewardTimes = listOf(NOON.minusSeconds(7_200), NOON.minusSeconds(3_600)))
        assertTrue(policy.rewardedAllowed(twoOfThree))
        assertFalse(policy.rewardedAllowed(twoOfThree.copy(rewardTimes = twoOfThree.rewardTimes + NOON.minusSeconds(60))))
        // Yesterday's rewards don't count.
        assertTrue(policy.rewardedAllowed(on(limit = 1).copy(rewardTimes = listOf(NOON.minusSeconds(86_400 * 2L)))))
    }

    @Test fun limitZero_neverOffers() {
        assertFalse(policy.rewardedAllowed(on(limit = 0)))
    }

    @Test fun removeAdsOwner_neverOffers() {
        assertFalse(policy.rewardedAllowed(on().copy(entitlements = Entitlements(ownsRemoveAds = true))))
        assertFalse(policy.rewardedAllowed(on().copy(entitlements = Entitlements(ownsPro = true))))
    }

    @Test fun consent_isRequired() {
        assertFalse(policy.rewardedAllowed(on().copy(consentResolved = false)))
        assertFalse(policy.rewardedAllowed(on().copy(canRequestAds = false)))
    }

    private fun controller(h: AdsHarness) =
        RewardedHintController(h.sdk, h.ads, h.store, h.clock, h.analytics).also { it.start(h.scope) }

    private fun ready(rewardedEnabled: Boolean = true): AdsHarness {
        val h = AdsHarness(tmp.root, AdsConfig(rewardedEnabled = rewardedEnabled))
        harness = h
        h.consent.onActivityResumed(activity)
        return h
    }

    @Test fun rewardIsGrantedOnlyOnTheEarnedCallback() = runBlocking {
        val h = ready()
        h.sdk.nextRewarded = FakeRewarded(earn = true)
        val c = controller(h)
        assertTrue(c.available.first())
        assertTrue(c.show(activity))
        assertEquals(1, h.store.history().rewardTimes.size)
    }

    @Test fun closingEarly_grantsNothing() = runBlocking {
        val h = ready()
        h.sdk.nextRewarded = FakeRewarded(earn = false)
        val c = controller(h)
        assertFalse(c.show(activity))
        assertTrue(h.store.history().rewardTimes.isEmpty())
    }

    @Test fun showFailure_grantsNothing() = runBlocking {
        val h = ready()
        h.sdk.nextRewarded = FakeRewarded(earn = true, fail = true)
        val c = controller(h)
        assertFalse(c.show(activity))
        assertTrue(h.store.history().rewardTimes.isEmpty())
    }

    @Test fun rcOff_neverLoadsOrOffers() = runBlocking {
        val h = ready(rewardedEnabled = false)
        h.sdk.nextRewarded = FakeRewarded(earn = true)
        val c = controller(h)
        assertTrue(h.sdk.rewardedLoads.isEmpty())
        assertFalse(c.available.first())
        assertFalse(c.show(activity))
    }

    @Test fun buyingRemoveAds_withdrawsTheOffer() = runBlocking {
        val h = ready()
        h.sdk.nextRewarded = FakeRewarded(earn = true)
        val c = controller(h)
        assertTrue(c.available.first())
        h.entitlements.value = Entitlements(ownsRemoveAds = true)
        assertFalse(c.available.first())
        assertFalse(c.show(activity))
    }
}
