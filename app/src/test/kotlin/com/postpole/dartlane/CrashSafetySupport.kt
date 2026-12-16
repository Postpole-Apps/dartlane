package com.postpole.dartlane

import android.app.Activity
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.postpole.dartlane.billing.BillingGateway
import com.postpole.dartlane.billing.OwnedPurchase
import com.postpole.dartlane.billing.ProductResult
import com.postpole.dartlane.billing.PurchaseUpdate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow

/** A DataStore whose reads and writes always fail with [error]. */
class ThrowingDataStore(private val error: Throwable = java.io.IOException("disk gone")) : DataStore<Preferences> {
    override val data: Flow<Preferences> = flow { throw error }

    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences = throw error
}

/** A gateway that answers normally except where an `*Error` is set, which is then thrown. */
class ThrowingGateway : BillingGateway {
    var connectError: Throwable? = null
    var productError: Throwable? = null
    var purchasesError: Throwable? = null
    var launchError: Throwable? = null

    override val updates: Flow<PurchaseUpdate> = emptyFlow()
    override val disconnects: Flow<Unit> = emptyFlow()

    override suspend fun connect(): Boolean {
        connectError?.let { throw it }
        return true
    }

    override suspend fun queryProduct(productId: String): ProductResult {
        productError?.let { throw it }
        return ProductResult.Loaded("$4.99")
    }

    override suspend fun queryPurchases(): List<OwnedPurchase>? {
        purchasesError?.let { throw it }
        return emptyList()
    }

    override fun launchPurchase(activity: Activity, productId: String): Boolean {
        launchError?.let { throw it }
        return true
    }

    override suspend fun acknowledge(token: String): Boolean = true
}
