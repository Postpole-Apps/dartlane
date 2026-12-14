package com.postpole.dartlane.billing

import android.app.Activity
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FakeGateway : BillingGateway {
    val updatesFlow = MutableSharedFlow<PurchaseUpdate>(extraBufferCapacity = 16)
    override val updates: Flow<PurchaseUpdate> = updatesFlow
    val disconnectsFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val disconnects: Flow<Unit> = disconnectsFlow

    var connectFailures = 0
    var connectCalls = 0
    var queryPurchasesCalls = 0

    /** Default answer for any product without an entry in [products]. */
    var product: ProductResult = ProductResult.Loaded("$4.99")
    val products = mutableMapOf<String, ProductResult>()
    val queriedProducts = mutableListOf<String>()
    var owned: List<OwnedPurchase>? = emptyList()
    var acknowledgeFailures = 0
    val acknowledged = mutableListOf<String>()
    val launched = mutableListOf<String>()

    override suspend fun connect(): Boolean {
        connectCalls++
        if (connectFailures > 0) {
            connectFailures--
            return false
        }
        return true
    }

    override suspend fun queryProduct(productId: String): ProductResult {
        queriedProducts += productId
        return products[productId] ?: product
    }

    override suspend fun queryPurchases(): List<OwnedPurchase>? {
        queryPurchasesCalls++
        return owned
    }

    override fun launchPurchase(activity: Activity, productId: String): Boolean {
        launched += productId
        return launchResult
    }

    var launchResult = true
    override suspend fun acknowledge(token: String): Boolean {
        acknowledged += token
        if (acknowledgeFailures > 0) {
            acknowledgeFailures--
            return false
        }
        return true
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class BillingRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()

    private val gateway = FakeGateway()
    private lateinit var dataStore: DataStore<Preferences>

    private fun TestScope.repo(): BillingRepository {
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler))
        dataStore = PreferenceDataStoreFactory.create(scope = scope) { File(tmp.root, "t.preferences_pb") }
        return BillingRepository(
            gateway, dataStore, scope,
            maxConnectAttempts = 3, initialBackoffMs = 10,
            maxAcknowledgeAttempts = 3, acknowledgeBackoffMs = 10,
            log = {},
        )
    }

    private val purchased = OwnedPurchase("tok", PurchaseStatus.PURCHASED, acknowledged = false, productIds = listOf(ProductIds.PRO))
    private fun pending(vararg ids: String) = OwnedPurchase("tok", PurchaseStatus.PENDING, false, ids.toList())

    private fun BillingRepository.isPro() = entitlements.value.isPro

    @Test fun purchased_grantsProAndAcknowledges() = runTest {
        val repo = repo()
        gateway.owned = listOf(purchased)
        repo.start()
        advanceUntilIdle()
        assertTrue(repo.isPro())
        assertEquals(listOf("tok"), gateway.acknowledged)
        assertEquals("$4.99", repo.price(ProductIds.PRO).first())
    }

    @Test fun alreadyAcknowledged_isNotAcknowledgedAgain() = runTest {
        val repo = repo()
        gateway.owned = listOf(purchased.copy(acknowledged = true))
        repo.start()
        advanceUntilIdle()
        assertTrue(repo.isPro())
        assertTrue(gateway.acknowledged.isEmpty())
    }

    @Test fun pending_doesNotGrantPro() = runTest {
        val repo = repo()
        repo.start()
        advanceUntilIdle()
        gateway.updatesFlow.emit(PurchaseUpdate.Purchases(listOf(pending(ProductIds.PRO))))
        advanceUntilIdle()
        assertFalse(repo.isPro())
        assertTrue(repo.pending(ProductIds.PRO).first())
        assertTrue(gateway.acknowledged.isEmpty())
    }

    @Test fun pending_thenPurchased_grantsPro() = runTest {
        val repo = repo()
        gateway.owned = listOf(pending(ProductIds.PRO))
        repo.start()
        advanceUntilIdle()
        assertFalse(repo.isPro())
        gateway.owned = listOf(purchased)
        repo.restore()
        advanceUntilIdle()
        assertTrue(repo.isPro())
        assertFalse(repo.pending(ProductIds.PRO).first())
    }

    @Test fun itemAlreadyOwned_restoresFromPlay() = runTest {
        val repo = repo()
        repo.start()
        advanceUntilIdle()
        assertFalse(repo.isPro())
        gateway.owned = listOf(purchased.copy(acknowledged = true))
        gateway.updatesFlow.emit(PurchaseUpdate.AlreadyOwned)
        advanceUntilIdle()
        assertTrue(repo.isPro())
    }

    @Test fun refund_revokesCachedPro() = runTest {
        val repo = repo()
        gateway.owned = listOf(purchased)
        repo.start()
        advanceUntilIdle()
        assertTrue(repo.isPro())
        gateway.owned = emptyList() // refunded / revoked
        repo.restore()
        advanceUntilIdle()
        assertFalse(repo.isPro())
    }

    @Test fun failedQuery_keepsCachedPro() = runTest {
        val repo = repo()
        gateway.owned = listOf(purchased)
        repo.start()
        advanceUntilIdle()
        gateway.owned = null // Play query failed: must not revoke
        repo.restore()
        advanceUntilIdle()
        assertTrue(repo.isPro())
    }

    @Test fun connect_retriesWithBackoff() = runTest {
        val repo = repo()
        gateway.connectFailures = 2
        gateway.owned = listOf(purchased)
        repo.start()
        advanceUntilIdle()
        assertEquals(3, gateway.connectCalls)
        assertTrue(repo.isPro())
    }

    @Test fun acknowledgeFailure_isRetried() = runTest {
        val repo = repo()
        gateway.owned = listOf(purchased)
        gateway.acknowledgeFailures = 2
        repo.start()
        advanceUntilIdle()
        assertTrue(repo.isPro())
        assertEquals(listOf("tok", "tok", "tok"), gateway.acknowledged)
    }

    @Test fun acknowledgeFailure_givesUpAfterMaxAttemptsButKeepsPro() = runTest {
        val repo = repo()
        gateway.owned = listOf(purchased)
        gateway.acknowledgeFailures = 10
        repo.start()
        advanceUntilIdle()
        assertTrue(repo.isPro())
        assertEquals(3, gateway.acknowledged.size)
    }

    @Test fun disconnect_triggersRefresh() = runTest {
        val repo = repo()
        repo.start()
        advanceUntilIdle()
        val before = gateway.queryPurchasesCalls
        gateway.owned = listOf(purchased.copy(acknowledged = true))
        gateway.disconnectsFlow.emit(Unit)
        advanceUntilIdle()
        assertEquals(before + 1, gateway.queryPurchasesCalls)
        assertTrue(repo.isPro())
    }

    @Test fun foreground_refreshesPurchases() = runTest {
        val repo = repo()
        repo.start()
        advanceUntilIdle()
        gateway.owned = listOf(purchased.copy(acknowledged = true))
        repo.onForeground()
        advanceUntilIdle()
        assertTrue(repo.isPro())
    }

    @Test fun unspecifiedState_doesNotGrantPro() = runTest {
        val repo = repo()
        gateway.owned = listOf(OwnedPurchase("tok", PurchaseStatus.UNSPECIFIED, false, listOf(ProductIds.PRO)))
        repo.start()
        advanceUntilIdle()
        assertFalse(repo.isPro())
        assertFalse(repo.pending(ProductIds.PRO).first())
        assertTrue(gateway.acknowledged.isEmpty())
    }

    @Test fun canceled_leavesStateUnchanged() = runTest {
        val repo = repo()
        repo.start()
        advanceUntilIdle()
        gateway.updatesFlow.emit(PurchaseUpdate.Canceled)
        advanceUntilIdle()
        assertFalse(repo.isPro())
        assertFalse(repo.pending(ProductIds.PRO).first())
        assertEquals("$4.99", repo.price(ProductIds.PRO).first())
    }

    @Test fun error_leavesStateUnchangedAndEmitsMessage() = runTest {
        val repo = repo()
        gateway.owned = listOf(purchased)
        repo.start()
        advanceUntilIdle()
        gateway.updatesFlow.emit(PurchaseUpdate.Error(6))
        advanceUntilIdle()
        assertTrue(repo.isPro())
        assertFalse(repo.pending(ProductIds.PRO).first())
        assertEquals(BillingMessage.PURCHASE_ERROR, repo.messages.first())
    }

    @Test fun missingProduct_marksUnavailable() = runTest {
        val repo = repo()
        gateway.product = ProductResult.Unavailable
        repo.start()
        advanceUntilIdle()
        assertTrue(repo.unavailable(ProductIds.PRO).first())
        assertEquals(null, repo.price(ProductIds.PRO).first())
        assertFalse(repo.isPro())
    }

    @Test fun failedProductQuery_isNotUnavailable() = runTest {
        val repo = repo()
        gateway.product = ProductResult.Failed
        repo.start()
        advanceUntilIdle()
        assertFalse(repo.unavailable(ProductIds.PRO).first())
        assertEquals(null, repo.price(ProductIds.PRO).first())
    }

    private class RecordingAnalytics : com.postpole.dartlane.analytics.Analytics {
        val events = mutableListOf<Pair<String, Map<String, Any>>>()
        val properties = mutableListOf<Pair<String, String?>>()
        val nonFatals = mutableListOf<Throwable>()
        override fun logEvent(name: String, params: Map<String, Any>) { events += name to params }
        override fun setUserProperty(name: String, value: String?) { properties += name to value }
        override fun logScreenView(screenName: String) = Unit
        override fun recordNonFatal(throwable: Throwable) { nonFatals += throwable }
    }

    private fun TestScope.repoWith(analytics: com.postpole.dartlane.analytics.Analytics): BillingRepository {
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler))
        dataStore = PreferenceDataStoreFactory.create(scope = scope) { File(tmp.root, "a.preferences_pb") }
        return BillingRepository(
            gateway, dataStore, scope,
            maxConnectAttempts = 3, initialBackoffMs = 10,
            maxAcknowledgeAttempts = 3, acknowledgeBackoffMs = 10,
            log = {}, analytics = analytics,
        )
    }

    @Test fun purchaseFlow_logsPurchaseWithValueCurrencyAndProduct() = runTest {
        val analytics = RecordingAnalytics()
        val repo = repoWith(analytics)
        gateway.product = ProductResult.Loaded("₹499", priceMicros = 499_000_000, currencyCode = "INR")
        repo.start()
        advanceUntilIdle()
        gateway.updatesFlow.emit(PurchaseUpdate.Purchases(listOf(purchased)))
        advanceUntilIdle()
        val purchase = analytics.events.single { it.first == "purchase" }.second
        assertEquals(499.0, purchase["value"])
        assertEquals("INR", purchase["currency"])
        assertEquals("pro", purchase["product"])
    }

    @Test fun refreshFindingPurchase_logsRestoredNotPurchase() = runTest {
        val analytics = RecordingAnalytics()
        val repo = repoWith(analytics)
        gateway.owned = listOf(purchased.copy(acknowledged = true))
        repo.start()
        advanceUntilIdle()
        assertEquals(listOf("purchase_restored"), analytics.events.map { it.first })
        assertEquals("pro", analytics.events.single().second["product"])
    }

    @Test fun purchaseError_isRecordedAsNonFatal() = runTest {
        val analytics = RecordingAnalytics()
        val repo = repoWith(analytics)
        repo.start()
        advanceUntilIdle()
        gateway.updatesFlow.emit(PurchaseUpdate.Error(6))
        advanceUntilIdle()
        assertTrue(analytics.nonFatals.single() is BillingException)
    }

    @Test fun connect_givesUpAfterMaxAttempts() = runTest {
        val repo = repo()
        gateway.connectFailures = 10
        repo.start()
        advanceUntilIdle()
        assertEquals(3, gateway.connectCalls)
        assertFalse(repo.isPro())
    }

    // ---- two products ----

    @Test fun restore_queriesBothProducts() = runTest {
        val repo = repo()
        repo.start()
        advanceUntilIdle()
        gateway.queriedProducts.clear()
        val queriesBefore = gateway.queryPurchasesCalls
        assertTrue(repo.restore())
        assertEquals(ProductIds.ALL, gateway.queriedProducts)
        assertEquals(queriesBefore + 1, gateway.queryPurchasesCalls)
    }

    @Test fun price_comesOnlyFromTheFakeFormattedPrice() = runTest {
        val repo = repo()
        gateway.products[ProductIds.PRO] = ProductResult.Loaded("PRO-FORMATTED", priceMicros = 1, currencyCode = "USD")
        gateway.products[ProductIds.REMOVE_ADS] = ProductResult.Loaded("ADS-FORMATTED", priceMicros = 2_000_000, currencyCode = "EUR")
        repo.start()
        advanceUntilIdle()
        assertEquals("PRO-FORMATTED", repo.price(ProductIds.PRO).first())
        assertEquals("ADS-FORMATTED", repo.price(ProductIds.REMOVE_ADS).first())
    }

    @Test fun removeAds_isOwnedWithoutPro_andLogsItsProduct() = runTest {
        val analytics = RecordingAnalytics()
        val repo = repoWith(analytics)
        repo.start()
        advanceUntilIdle()
        val tok = OwnedPurchase("ra", PurchaseStatus.PURCHASED, acknowledged = false, productIds = listOf(ProductIds.REMOVE_ADS))
        gateway.updatesFlow.emit(PurchaseUpdate.Purchases(listOf(tok)))
        advanceUntilIdle()
        assertEquals(Entitlements(ownsPro = false, ownsRemoveAds = true), repo.entitlements.value)
        assertEquals("remove_ads", analytics.events.single { it.first == "purchase" }.second["product"])
        assertEquals("remove_ads", analytics.properties.last { it.first == "entitlement" }.second)
    }
}
