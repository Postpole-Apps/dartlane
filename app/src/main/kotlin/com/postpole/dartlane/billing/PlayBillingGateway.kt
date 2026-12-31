package com.postpole.dartlane.billing

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.QueryProductDetailsResult
import com.android.billingclient.api.queryPurchasesAsync
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.cancellation.CancellationException

class PlayBillingGateway(
    context: Context,
    private val productIds: List<String> = ProductIds.ALL,
    /** Receives every exception the Play client throws; the gateway then reports plain failure. */
    private val onError: (Throwable) -> Unit = {},
) : BillingGateway {

    private fun report(e: Throwable) {
        runCatching { onError(e) }
    }

    private val _updates = MutableSharedFlow<PurchaseUpdate>(extraBufferCapacity = 16)
    override val updates: Flow<PurchaseUpdate> = _updates.asSharedFlow()

    private val _disconnects = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val disconnects: Flow<Unit> = _disconnects.asSharedFlow()

    private class LaunchableProduct(val details: ProductDetails, val offerToken: String)

    private class Loaded(val result: ProductResult, val launchable: LaunchableProduct?)

    private val loadLock = Mutex()
    private val loaded = HashMap<String, Loaded>()
    private var loadedAtMs = Long.MIN_VALUE

    @Volatile
    private var launchable: Map<String, LaunchableProduct> = emptyMap()

    private val client: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(
            PurchasesUpdatedListener { result, purchases ->
                _updates.tryEmit(
                    when (result.responseCode) {
                        BillingClient.BillingResponseCode.OK ->
                            PurchaseUpdate.Purchases(
                                purchases.orEmpty()
                                    .filter { p -> p.products.any { it in productIds } }
                                    .map { it.toOwned() },
                            )
                        BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> PurchaseUpdate.AlreadyOwned
                        BillingClient.BillingResponseCode.USER_CANCELED -> PurchaseUpdate.Canceled
                        else -> PurchaseUpdate.Error(result.responseCode)
                    },
                )
            },
        )
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    override suspend fun connect(): Boolean = try {
        connectOrThrow()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        report(e)
        false
    }

    private suspend fun connectOrThrow(): Boolean {
        if (client.isReady) return true
        val done = CompletableDeferred<Boolean>()
        client.startConnection(
            object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    done.complete(result.responseCode == BillingClient.BillingResponseCode.OK)
                }

                override fun onBillingServiceDisconnected() {
                    done.complete(false)
                    _disconnects.tryEmit(Unit)
                }
            },
        )
        return done.await()
    }

    /**
     * All our products are queried in one request; a second call shortly after (the repository asks
     * for each product in turn) reuses that answer.
     */
    override suspend fun queryProduct(productId: String): ProductResult = loadLock.withLock {
        try {
            val now = SystemClock.elapsedRealtime()
            val fresh = loadedAtMs != Long.MIN_VALUE && now - loadedAtMs < REUSE_WINDOW_MS && productId in loaded
            if (!fresh) loadAll()
            loaded[productId]?.result ?: ProductResult.Failed
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            report(e)
            ProductResult.Failed
        }
    }

    private suspend fun loadAll() {
        loaded.clear()
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                productIds.map {
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(it)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build()
                },
            )
            .build()
        // The ktx wrapper drops unfetchedProductList, so use the callback API to see status codes.
        val done = CompletableDeferred<Pair<BillingResult, QueryProductDetailsResult>>()
        client.queryProductDetailsAsync(params) { billingResult, queryResult ->
            done.complete(billingResult to queryResult)
        }
        val (billingResult, result) = done.await()
        loadedAtMs = SystemClock.elapsedRealtime()
        if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
            Log.w(TAG, "queryProductDetails failed: ${billingResult.responseCode}")
            productIds.forEach { loaded[it] = Loaded(ProductResult.Failed, null) }
            return
        }
        result.unfetchedProductList.forEach {
            Log.w(TAG, "Product ${it.productId} not fetched, status code ${it.statusCode}")
        }
        val usable = HashMap<String, LaunchableProduct>()
        productIds.forEach { id ->
            val details = result.productDetailsList.firstOrNull { it.productId == id }
            val offers = details?.oneTimePurchaseOfferDetailsList.orEmpty()
                .mapNotNull { o -> o.offerToken?.takeIf { it.isNotEmpty() }?.let { o to it } }
            // The legacy single-offer getter returns the legacy-compatible purchase option; prefer it.
            @Suppress("DEPRECATION")
            val legacyToken = details?.oneTimePurchaseOfferDetails?.offerToken
            val chosen = offers.firstOrNull { it.second == legacyToken } ?: offers.firstOrNull()
            if (details == null || chosen == null) {
                loaded[id] = Loaded(ProductResult.Unavailable, null)
            } else {
                val product = LaunchableProduct(details, chosen.second)
                usable[id] = product
                loaded[id] = Loaded(
                    ProductResult.Loaded(
                        formattedPrice = chosen.first.formattedPrice,
                        priceMicros = chosen.first.priceAmountMicros,
                        currencyCode = chosen.first.priceCurrencyCode,
                    ),
                    product,
                )
            }
        }
        launchable = usable
    }

    override suspend fun queryPurchases(): List<OwnedPurchase>? = try {
        queryPurchasesOrThrow()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        report(e)
        null
    }

    private suspend fun queryPurchasesOrThrow(): List<OwnedPurchase>? {
        val result = client.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build(),
        )
        if (result.billingResult.responseCode != BillingClient.BillingResponseCode.OK) return null
        return result.purchasesList
            .filter { p -> p.products.any { it in productIds } }
            .map { it.toOwned() }
    }

    override fun launchPurchase(activity: Activity, productId: String): Boolean = try {
        launchPurchaseOrThrow(activity, productId)
    } catch (e: Exception) {
        report(e)
        false
    }

    private fun launchPurchaseOrThrow(activity: Activity, productId: String): Boolean {
        val product = launchable[productId] ?: return false
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(product.details)
                        .setOfferToken(product.offerToken)
                        .build(),
                ),
            )
            .build()
        return client.launchBillingFlow(activity, params).responseCode ==
            BillingClient.BillingResponseCode.OK
    }

    override suspend fun acknowledge(token: String): Boolean = try {
        val result = client.acknowledgePurchase(
            AcknowledgePurchaseParams.newBuilder().setPurchaseToken(token).build(),
        )
        result.responseCode == BillingClient.BillingResponseCode.OK
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        report(e)
        false
    }

    private companion object {
        const val TAG = "PlayBillingGateway"
        const val REUSE_WINDOW_MS = 5_000L
    }

    private fun Purchase.toOwned() = OwnedPurchase(
        token = purchaseToken,
        status = when (purchaseState) {
            Purchase.PurchaseState.PURCHASED -> PurchaseStatus.PURCHASED
            Purchase.PurchaseState.PENDING -> PurchaseStatus.PENDING
            else -> PurchaseStatus.UNSPECIFIED
        },
        acknowledged = isAcknowledged,
        productIds = products.filter { it in productIds },
    )
}
