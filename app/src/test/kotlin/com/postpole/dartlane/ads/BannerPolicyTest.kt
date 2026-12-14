package com.postpole.dartlane.ads

import com.postpole.dartlane.billing.Entitlements
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BannerPolicyTest {
    private val policy = policyAt()
    private fun allowed(s: AdsState) = policy.bannerAllowed(s, BannerScreen.LEVELS)

    @Test fun allowed_onlyWithEverythingTrue() {
        assertTrue(allowed(allowingState()))
        assertFalse(allowed(allowingState().copy(config = AdsConfig(adsEnabled = false))))
        assertFalse(allowed(allowingState().copy(config = AdsConfig(bannerEnabled = false))))
        assertFalse(allowed(allowingState().copy(entitlements = Entitlements(ownsRemoveAds = true))))
        assertFalse(allowed(allowingState().copy(entitlements = Entitlements(ownsPro = true))))
        assertFalse(allowed(allowingState().copy(consentResolved = false)))
        assertFalse(allowed(allowingState().copy(canRequestAds = false)))
    }

    @Test fun levelsIsTheOnlyPlacement() {
        assertEquals(listOf(BannerScreen.LEVELS), BannerScreen.entries)
    }

    @Test fun adsHidden_slotIsHidden() {
        val hidden = allowed(allowingState().copy(entitlements = Entitlements(ownsRemoveAds = true)))
        assertEquals(BannerSlotState.HIDDEN, bannerSlotState(hidden, BannerLoad.LOADED))
        assertEquals(BannerSlotState.HIDDEN, bannerSlotState(hidden, BannerLoad.LOADING))
    }

    @Test fun slot_reservesThenCollapses() {
        assertEquals(BannerSlotState.LOADING, bannerSlotState(true, BannerLoad.LOADING))
        assertEquals(BannerSlotState.LOADED, bannerSlotState(true, BannerLoad.LOADED))
        assertEquals(BannerSlotState.COLLAPSED, bannerSlotState(true, BannerLoad.FAILED))
    }
}
