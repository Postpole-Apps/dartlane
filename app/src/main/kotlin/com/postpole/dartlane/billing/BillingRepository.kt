package com.postpole.dartlane.billing

import android.app.Activity
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import com.postpole.dartlane.analytics.Analytics
import com.postpole.dartlane.analytics.AnalyticsEvents
import com.postpole.dartlane.analytics.AnalyticsParams
import com.postpole.dartlane.analytics.AnalyticsUserProperties
import com.postpole.dartlane.analytics.NoOpAnalytics
import com.postpole.dartlane.data.retryReads
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.cancellation.CancellationException

/**
 * Owns the entitlements (Pro and Remove ads). [entitlements] is cached in DataStore for instant
 * startup but is reconciled with Play on every connect and foreground, so refunds/revocations
 * remove access. A refund of one product leaves the other.
 */
class BillingRepository(
    private val gateway: BillingGateway,
    private val dataStore: DataStore<Preferences>,
    private val scope: CoroutineScope,
    private val maxConnectAttempts: Int = 5,
    private val initialBackoffMs: Long = 1_000,
    private val maxAcknowledgeAttempts: Int = 3,
    private val acknowledgeBackoffMs: Long = 500,
    private val log: (String) -> Unit = { Log.w("BillingRepository", it) },
    private val analytics: Analytics = NoOpAnalytics,
    private val readRetries: Int = 5,
    private val readRetryDelayMs: Long = 1_000,
) {
    private enum class Source { PURCHASE_FLOW, REFRESH }

    @Volatile
    private var loadedProducts: Map<String, ProductResult.Loaded> = emptyMap()

    /**
     * The stored entitlement cache. A failed read is recorded and retried with backoff, so the last
     * cached value stays meanwhile and later writes show up once storage recovers. [onFailure] may emit
     * a fallback.
     */
    private fun cachedPrefs(onFailure: suspend FlowCollector<Preferences>.() -> Unit = {}): Flow<Preferences> =
        dataStore.data.retryReads(maxRetries = readRetries, initialDelayMs = readRetryDelayMs) { e ->
            recordSafely(e)
            onFailure()
        }

    private fun recordSafely(e: Throwable) {
        runCatching { analytics.recordNonFatal(e) }
    }

    /**
     * Entitlements this repository wrote itself (after a successful [dataStore] edit). Merged into the
     * flows below so a purchase or restore shows even if reading the store back keeps failing.
     */
    private val written = MutableStateFlow<Entitlements?>(null)

    val entitlements: StateFlow<Entitlements> = merge(
        cachedPrefs().map {
            Entitlements(
                ownsPro = it[OWNS_PRO] ?: it[LEGACY_IS_PRO] ?: false,
                ownsRemoveAds = it[OWNS_REMOVE_ADS] ?: false,
            )
        },
        written.filterNotNull(),
    ).stateIn(scope, SharingStarted.Eagerly, Entitlements())

    val isPro: StateFlow<Boolean> = entitlements.map { it.isPro }
        .stateIn(scope, SharingStarted.Eagerly, false)

    /**
     * Like [isPro], but null until the stored entitlement has been read, so a gate can tell
     * "not Pro" from "not known yet". Read-only view of the same stored flags.
     */
    val isProOrUnknown: StateFlow<Boolean?> = merge(
        flow<Boolean?> {
            var seen = false
            // If nothing was ever read, a failure reports "not Pro" rather than leaving route gates on
            // "unknown" forever; the retried read then corrects it.
            cachedPrefs {
                if (!seen) {
                    seen = true
                    emit(emptyPreferences())
                }
            }.collect {
                seen = true
                emit(it[OWNS_PRO] ?: it[LEGACY_IS_PRO] ?: false)
            }
        },
        written.filterNotNull().map<Entitlements, Boolean?> { it.ownsPro },
    ).stateIn(scope, SharingStarted.Eagerly, null)

    private val prices = MutableStateFlow<Map<String, String>>(emptyMap())

    /** Localized price (`ProductDetails.formattedPrice` only) of [productId], null until loaded. */
    fun price(productId: String): Flow<String?> = prices.map { it[productId] }.distinctUntilChanged()

    private val pendingIds = MutableStateFlow<Set<String>>(emptySet())

    /** True while a purchase of [productId] is PENDING (not yet paid); it is not owned then. */
    fun pending(productId: String): Flow<Boolean> = pendingIds.map { productId in it }.distinctUntilChanged()

    private val unavailableIds = MutableStateFlow<Set<String>>(emptySet())

    /** True when Play answered but [productId] isn't available (so don't show "loading"). */
    fun unavailable(productId: String): Flow<Boolean> = unavailableIds.map { productId in it }.distinctUntilChanged()

    private val _messages = Channel<BillingMessage>(Channel.BUFFERED)

    /** One-shot messages for the UI (purchase errors, launch failures). */
    val messages: Flow<BillingMessage> = _messages.receiveAsFlow()

    private val refreshLock = Mutex()
    private var started = false

    /** Call once at app start. Connects, loads products, restores purchases. */
    fun start() {
        if (started) return
        started = true
        scope.launch {
            entitlements.map { it.analyticsName }.distinctUntilChanged().collect {
                try {
                    analytics.setUserProperty(AnalyticsUserProperties.ENTITLEMENT, it)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    recordSafely(e)
                }
            }
        }
        scope.launch {
            // A failing gateway flow ends here; the cached entitlement stays and refresh() still works.
            gateway.updates.catch { e ->
                if (e is CancellationException) throw e
                recordSafely(e)
            }.collect(::onUpdate)
        }
        scope.launch {
            gateway.disconnects.catch { e ->
                if (e is CancellationException) throw e
                recordSafely(e)
            }.collect { refresh() }
        }
        scope.launch { refresh() }
    }

    /**
     * Reconnects if needed, then re-queries product details and owned purchases (both products).
     * Returns false on any failure, including a throwing gateway: the cached entitlement is kept.
     */
    suspend fun refresh(): Boolean = refreshLock.withLock {
        try {
            doRefresh()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            recordSafely(e)
            // Products with no price yet read as "not available right now" instead of loading forever.
            unavailableIds.value = unavailableIds.value + ProductIds.ALL.filter { it !in prices.value }
            false
        }
    }

    private suspend fun doRefresh(): Boolean {
        if (!connectWithRetry()) return false
        val loaded = HashMap(loadedProducts)
        val newPrices = HashMap(prices.value)
        val unavailable = HashSet(unavailableIds.value)
        for (id in ProductIds.ALL) {
            when (val product = gateway.queryProduct(id)) {
                is ProductResult.Loaded -> {
                    loaded[id] = product
                    newPrices[id] = product.formattedPrice
                    unavailable -= id
                }
                ProductResult.Unavailable -> {
                    loaded.remove(id)
                    newPrices.remove(id)
                    unavailable += id
                }
                ProductResult.Failed ->
                    analytics.recordNonFatal(BillingException("Product details query failed"))
            }
        }
        loadedProducts = loaded
        prices.value = newPrices
        unavailableIds.value = unavailable
        val owned = gateway.queryPurchases()
        if (owned == null) {
            analytics.recordNonFatal(BillingException("Purchases query failed"))
            return false
        }
        applyPurchases(owned, revokeIfAbsent = true, source = Source.REFRESH)
        return true
    }

    /** User-initiated restore: re-checks both products. */
    suspend fun restore(): Boolean = refresh()

    /** Call when the app comes to the foreground to pick up pending completions and refunds. */
    fun onForeground() {
        if (started) scope.launch { refresh() }
    }

    /** The trigger (where the Pro screen was opened from) of each purchase flow started, by product id. */
    private val purchaseTriggers = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** [trigger] is an enum-like constant (such as `expert_locked`); it is logged on `purchase_started` and `purchase`. */
    fun launchPurchase(activity: Activity, productId: String, trigger: String? = null): Boolean {
        if (trigger != null) purchaseTriggers[productId] = trigger else purchaseTriggers.remove(productId)
        val launched = try {
            gateway.launchPurchase(activity, productId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            recordSafely(e)
            false
        }
        if (launched) {
            analytics.logEvent(AnalyticsEvents.PURCHASE_STARTED, productParams(productId))
        } else {
            analytics.recordNonFatal(BillingException("Could not launch purchase flow"))
            _messages.trySend(BillingMessage.LAUNCH_FAILED)
        }
        return launched
    }

    private suspend fun onUpdate(update: PurchaseUpdate) {
        try {
            handleUpdate(update)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            recordSafely(e)
        }
    }

    private suspend fun handleUpdate(update: PurchaseUpdate) {
        when (update) {
            is PurchaseUpdate.Purchases ->
                applyPurchases(update.purchases, revokeIfAbsent = false, source = Source.PURCHASE_FLOW)
            PurchaseUpdate.AlreadyOwned -> refresh()
            PurchaseUpdate.Canceled -> Unit
            is PurchaseUpdate.Error -> {
                log("Purchase failed with code ${update.code}")
                analytics.recordNonFatal(BillingException("Purchase failed with code ${update.code}"))
                _messages.trySend(BillingMessage.PURCHASE_ERROR)
            }
        }
    }

    private suspend fun applyPurchases(purchases: List<OwnedPurchase>, revokeIfAbsent: Boolean, source: Source) {
        val purchased = purchases.filter { it.status == PurchaseStatus.PURCHASED }
        val ownedIds = purchased.flatMap { it.productIds }.toSet()
        val pending = purchases.filter { it.status == PurchaseStatus.PENDING }
            .flatMap { it.productIds }.toSet() - ownedIds
        // A refresh sees every purchase, so it replaces the pending set; a purchase-flow update only adds.
        pendingIds.value = if (revokeIfAbsent) pending else (pendingIds.value - ownedIds) + pending

        val cached = dataStore.data.first()
        val wasPro = cached[OWNS_PRO] ?: cached[LEGACY_IS_PRO] ?: false
        val wasRemoveAds = cached[OWNS_REMOVE_ADS] ?: false
        val nowPro = ProductIds.PRO in ownedIds || (!revokeIfAbsent && wasPro)
        val nowRemoveAds = ProductIds.REMOVE_ADS in ownedIds || (!revokeIfAbsent && wasRemoveAds)
        if (nowPro != wasPro || nowRemoveAds != wasRemoveAds || cached[LEGACY_IS_PRO] != null) {
            dataStore.edit {
                it[OWNS_PRO] = nowPro
                it[OWNS_REMOVE_ADS] = nowRemoveAds
                it.remove(LEGACY_IS_PRO)
            }
            written.value = Entitlements(ownsPro = nowPro, ownsRemoveAds = nowRemoveAds)
        }
        if (nowPro && !wasPro) logPurchaseEvent(ProductIds.PRO, source)
        if (nowRemoveAds && !wasRemoveAds) logPurchaseEvent(ProductIds.REMOVE_ADS, source)
        purchased.filter { !it.acknowledged }.map { it.token }.distinct().forEach { acknowledgeWithRetry(it) }
    }

    /** `purchase` (with value + currency) for a fresh buy, `purchase_restored` when found on refresh/restore. */
    private fun logPurchaseEvent(productId: String, source: Source) {
        val base = productParams(productId)
        when (source) {
            Source.PURCHASE_FLOW -> {
                val product = loadedProducts[productId]
                val params = buildMap<String, Any> {
                    putAll(base)
                    if (product != null && product.priceMicros > 0 && product.currencyCode.isNotEmpty()) {
                        put(AnalyticsParams.VALUE, product.priceMicros / 1_000_000.0)
                        put(AnalyticsParams.CURRENCY, product.currencyCode)
                    }
                }
                analytics.logEvent(AnalyticsEvents.PURCHASE, params)
            }
            Source.REFRESH -> analytics.logEvent(AnalyticsEvents.PURCHASE_RESTORED, base)
        }
    }

    private fun productParams(productId: String): Map<String, Any> = buildMap {
        put(
            AnalyticsParams.PRODUCT,
            if (productId == ProductIds.PRO) AnalyticsParams.PRODUCT_PRO else AnalyticsParams.PRODUCT_REMOVE_ADS,
        )
        purchaseTriggers[productId]?.let { put(AnalyticsParams.TRIGGER, it) }
    }

    /** Play refunds unacknowledged purchases after 3 days, so retry now; the next refresh retries again. */
    private suspend fun acknowledgeWithRetry(token: String) {
        var backoff = acknowledgeBackoffMs
        repeat(maxAcknowledgeAttempts) { attempt ->
            if (gateway.acknowledge(token)) return
            log("Acknowledge failed (attempt ${attempt + 1}/$maxAcknowledgeAttempts)")
            if (attempt < maxAcknowledgeAttempts - 1) {
                delay(backoff)
                backoff = (backoff * 2).coerceAtMost(MAX_BACKOFF_MS)
            }
        }
        analytics.recordNonFatal(BillingException("Acknowledge failed after $maxAcknowledgeAttempts attempts"))
    }

    private suspend fun connectWithRetry(): Boolean {
        var backoff = initialBackoffMs
        repeat(maxConnectAttempts) { attempt ->
            if (gateway.connect()) return true
            if (attempt < maxConnectAttempts - 1) {
                delay(backoff)
                backoff = (backoff * 2).coerceAtMost(MAX_BACKOFF_MS)
            }
        }
        return false
    }

    private companion object {
        val OWNS_PRO = booleanPreferencesKey("owns_pro")
        val OWNS_REMOVE_ADS = booleanPreferencesKey("owns_remove_ads")

        /** The template's old single-product key; read once and then dropped. */
        val LEGACY_IS_PRO = booleanPreferencesKey("is_pro")
        const val MAX_BACKOFF_MS = 15_000L
    }
}
