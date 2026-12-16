package com.postpole.dartlane.billing

import android.app.Activity
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.postpole.dartlane.FlakyReadDataStore
import com.postpole.dartlane.ThrowingDataStore
import com.postpole.dartlane.ThrowingGateway
import com.postpole.dartlane.ads.RecordingAnalytics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import java.io.File

/** A throwing gateway or DataStore never crashes billing, loses the cached entitlement, or hides the Pro screen state. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class BillingCrashSafetyTest {
    private fun activity(): Activity = Robolectric.buildActivity(Activity::class.java).get()

    @get:Rule val tmp = TemporaryFolder()

    private val gateway = ThrowingGateway()
    private val analytics = RecordingAnalytics()

    private suspend fun TestScope.repoWithCachedPro(): BillingRepository {
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler))
        val store = PreferenceDataStoreFactory.create(scope = scope) { File(tmp.root, "t.preferences_pb") }
        store.edit { it[booleanPreferencesKey("owns_pro")] = true }
        return BillingRepository(
            gateway, store, scope,
            maxConnectAttempts = 1, initialBackoffMs = 1, log = {}, analytics = analytics,
        )
    }

    @Test fun connectThrows_keepsCachedPro_recordsNonFatal_andRefreshReturnsFalse() = runTest {
        val repo = repoWithCachedPro()
        advanceUntilIdle()
        assertTrue(repo.entitlements.value.isPro)
        gateway.connectError = IllegalStateException("connect")
        assertFalse(repo.refresh())
        assertTrue(repo.entitlements.value.isPro)
        assertEquals(1, analytics.nonFatals.size)
        assertEquals("connect", analytics.nonFatals.single().message)
    }

    @Test fun productQueryThrows_keepsCachedPro_andProScreenShowsUnavailable() = runTest {
        val repo = repoWithCachedPro()
        advanceUntilIdle()
        gateway.productError = IllegalStateException("products")
        assertFalse(repo.refresh())
        assertTrue(repo.entitlements.value.isPro)
        assertTrue(repo.unavailable(ProductIds.PRO).first())
        assertNull(repo.price(ProductIds.PRO).first())
        assertEquals(1, analytics.nonFatals.size)
    }

    @Test fun purchasesQueryThrows_doesNotRevokeCachedPro() = runTest {
        val repo = repoWithCachedPro()
        advanceUntilIdle()
        gateway.purchasesError = IllegalStateException("purchases")
        assertFalse(repo.refresh())
        assertTrue(repo.entitlements.value.isPro)
        assertEquals(1, analytics.nonFatals.size)
    }

    @Test fun restoreWithThrowingGateway_returnsFalse() = runTest {
        val repo = repoWithCachedPro()
        gateway.connectError = IllegalStateException("restore")
        assertFalse(repo.restore())
        assertEquals(1, analytics.nonFatals.size)
    }

    @Test fun launchThrows_returnsFalse_recordsNonFatal_andSendsLaunchFailedMessage() = runTest {
        val repo = repoWithCachedPro()
        gateway.launchError = IllegalStateException("launch")
        assertFalse(repo.launchPurchase(activity(), ProductIds.PRO))
        assertTrue(analytics.nonFatals.any { it.message == "launch" })
        assertEquals(BillingMessage.LAUNCH_FAILED, repo.messages.first())
    }

    @Test fun cancellationInRefresh_propagates_andIsNotRecorded() = runTest {
        val repo = repoWithCachedPro()
        gateway.connectError = CancellationException("cancelled")
        try {
            repo.refresh()
            fail("CancellationException must propagate")
        } catch (e: CancellationException) {
            assertEquals("cancelled", e.message)
        }
        assertTrue(analytics.nonFatals.isEmpty())
    }

    @Test fun cancellationInLaunch_propagates() = runTest {
        val repo = repoWithCachedPro()
        gateway.launchError = CancellationException("cancelled")
        try {
            repo.launchPurchase(activity(), ProductIds.PRO)
            fail("CancellationException must propagate")
        } catch (e: CancellationException) {
            assertTrue(analytics.nonFatals.isEmpty())
        }
    }

    private fun TestScope.flakyStore(): Pair<FlakyReadDataStore, CoroutineScope> {
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler))
        val real = PreferenceDataStoreFactory.create(scope = scope) { File(tmp.root, "flaky.preferences_pb") }
        return FlakyReadDataStore(real) to scope
    }

    @Test fun readFails_thenRecovers_retryRestoresCachedPro() = runTest {
        val (store, scope) = flakyStore()
        store.edit { it[booleanPreferencesKey("owns_pro")] = true }
        store.failReads = true
        val repo = BillingRepository(
            gateway, store, scope, log = {}, analytics = analytics, readRetries = 3, readRetryDelayMs = 1,
        )
        runCurrent()
        assertFalse(repo.entitlements.value.isPro)
        assertEquals(false, repo.isProOrUnknown.value)
        store.failReads = false
        advanceUntilIdle() // the retry re-subscribes to the real store
        store.data.first() // real file IO happens off the test scheduler; wait for it
        advanceUntilIdle()
        assertTrue(repo.entitlements.value.isPro)
        assertEquals(true, repo.isProOrUnknown.value)
        assertTrue(analytics.nonFatals.isNotEmpty())
    }

    @Test fun readFails_thenPurchaseIsApplied_updatesEntitlements() = runTest {
        val (store, scope) = flakyStore()
        store.failReads = true
        val repo = BillingRepository(
            gateway, store, scope, maxConnectAttempts = 1, initialBackoffMs = 1, log = {},
            analytics = analytics, readRetries = 1, readRetryDelayMs = 1,
        )
        advanceUntilIdle() // retries exhausted: the read collectors have ended
        assertFalse(repo.entitlements.value.isPro)
        assertEquals(false, repo.isProOrUnknown.value)

        store.failReads = false
        gateway.purchases = listOf(
            OwnedPurchase("token", PurchaseStatus.PURCHASED, acknowledged = true, productIds = listOf(ProductIds.PRO)),
        )
        assertTrue(repo.refresh())
        advanceUntilIdle()
        assertTrue(repo.entitlements.value.isPro)
        assertTrue(repo.isPro.value)
        assertEquals(true, repo.isProOrUnknown.value)
    }

    @Test fun failingEntitlementRead_recordsNonFatal_andFallsBackToNotPro() = runTest {
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler))
        val repo = BillingRepository(gateway, ThrowingDataStore(), scope, log = {}, analytics = analytics)
        advanceUntilIdle()
        assertFalse(repo.entitlements.value.isPro)
        // Not stuck on "unknown": route gates can decide.
        assertEquals(false, repo.isProOrUnknown.value)
        assertTrue(analytics.nonFatals.isNotEmpty())
    }
}
