package com.postpole.dartlane.ui.pro

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.postpole.dartlane.billing.BillingRepository
import com.postpole.dartlane.billing.BillingMessage
import com.postpole.dartlane.billing.ProductIds
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ProViewModel @Inject constructor(
    private val billing: BillingRepository,
) : ViewModel() {
    val isPro: StateFlow<Boolean> = billing.isPro
    val price: StateFlow<String?> = billing.price(ProductIds.PRO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val pending: StateFlow<Boolean> = billing.pending(ProductIds.PRO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val productUnavailable: StateFlow<Boolean> = billing.unavailable(ProductIds.PRO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val messages: Flow<BillingMessage> = billing.messages

    fun buy(activity: Activity) {
        billing.launchPurchase(activity, ProductIds.PRO)
    }

    fun restore() {
        viewModelScope.launch { billing.restore() }
    }
}
