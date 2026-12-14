package com.postpole.dartlane.billing

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class EntitlementTest {
    @get:Rule val tmp = TemporaryFolder()
    private val gateway = FakeGateway()
    private lateinit var dataStore: DataStore<Preferences>

    @Test fun adsHiddenAndIsPro_forEveryCombination() {
        Entitlements().let {
            assertFalse(it.adsHidden); assertFalse(it.isPro); assertEquals("free", it.analyticsName)
        }
        Entitlements(ownsRemoveAds = true).let {
            assertTrue(it.adsHidden); assertFalse(it.isPro); assertEquals("remove_ads", it.analyticsName)
        }
        Entitlements(ownsPro = true).let {
            assertTrue(it.adsHidden); assertTrue(it.isPro); assertEquals("pro", it.analyticsName)
        }
        Entitlements(ownsPro = true, ownsRemoveAds = true).let {
            assertTrue(it.adsHidden); assertTrue(it.isPro); assertEquals("pro", it.analyticsName) // pro wins
        }
    }

    private fun TestScope.repo(): BillingRepository {
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler))
        dataStore = PreferenceDataStoreFactory.create(scope = scope) { File(tmp.root, "e.preferences_pb") }
        return BillingRepository(
            gateway, dataStore, scope,
            maxConnectAttempts = 2, initialBackoffMs = 1,
            maxAcknowledgeAttempts = 1, acknowledgeBackoffMs = 1,
            log = {},
        )
    }

    private fun owned(vararg ids: String, status: PurchaseStatus = PurchaseStatus.PURCHASED) =
        OwnedPurchase("t-${ids.joinToString("-")}", status, acknowledged = true, productIds = ids.toList())

    @Test fun noneOwned() = runTest {
        val repo = repo()
        repo.start()
        advanceUntilIdle()
        assertEquals(Entitlements(), repo.entitlements.value)
    }

    @Test fun removeAdsOnly() = runTest {
        val repo = repo()
        gateway.owned = listOf(owned(ProductIds.REMOVE_ADS))
        repo.start()
        advanceUntilIdle()
        assertEquals(Entitlements(ownsRemoveAds = true), repo.entitlements.value)
        assertTrue(repo.entitlements.value.adsHidden)
        assertFalse(repo.isPro.value)
    }

    @Test fun proOnly_alsoHidesAds() = runTest {
        val repo = repo()
        gateway.owned = listOf(owned(ProductIds.PRO))
        repo.start()
        advanceUntilIdle()
        assertEquals(Entitlements(ownsPro = true), repo.entitlements.value)
        assertTrue(repo.entitlements.value.adsHidden)
        assertTrue(repo.isPro.value)
    }

    @Test fun both() = runTest {
        val repo = repo()
        gateway.owned = listOf(owned(ProductIds.PRO), owned(ProductIds.REMOVE_ADS))
        repo.start()
        advanceUntilIdle()
        assertEquals(Entitlements(ownsPro = true, ownsRemoveAds = true), repo.entitlements.value)
    }

    @Test fun refundOfProLeavesRemoveAds() = runTest {
        val repo = repo()
        gateway.owned = listOf(owned(ProductIds.PRO), owned(ProductIds.REMOVE_ADS))
        repo.start()
        advanceUntilIdle()
        gateway.owned = listOf(owned(ProductIds.REMOVE_ADS))
        repo.restore()
        advanceUntilIdle()
        assertEquals(Entitlements(ownsPro = false, ownsRemoveAds = true), repo.entitlements.value)
    }

    @Test fun refundOfRemoveAdsLeavesPro() = runTest {
        val repo = repo()
        gateway.owned = listOf(owned(ProductIds.PRO), owned(ProductIds.REMOVE_ADS))
        repo.start()
        advanceUntilIdle()
        gateway.owned = listOf(owned(ProductIds.PRO))
        repo.restore()
        advanceUntilIdle()
        assertEquals(Entitlements(ownsPro = true, ownsRemoveAds = false), repo.entitlements.value)
    }

    @Test fun pendingIsNotOwned() = runTest {
        val repo = repo()
        gateway.owned = listOf(owned(ProductIds.REMOVE_ADS, status = PurchaseStatus.PENDING))
        repo.start()
        advanceUntilIdle()
        assertEquals(Entitlements(), repo.entitlements.value)
        assertFalse(repo.entitlements.value.adsHidden)
    }

    @Test fun purchaseFlowUpdateAddsWithoutRevokingTheOther() = runTest {
        val repo = repo()
        gateway.owned = listOf(owned(ProductIds.PRO))
        repo.start()
        advanceUntilIdle()
        gateway.updatesFlow.emit(PurchaseUpdate.Purchases(listOf(owned(ProductIds.REMOVE_ADS))))
        advanceUntilIdle()
        assertEquals(Entitlements(ownsPro = true, ownsRemoveAds = true), repo.entitlements.value)
    }
}
