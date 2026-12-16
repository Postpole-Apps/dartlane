package com.postpole.dartlane.ui.pro

import android.app.Activity
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.postpole.dartlane.ads.NoProPromptSignals
import com.postpole.dartlane.ads.ProPromptSignals
import com.postpole.dartlane.analytics.Analytics
import com.postpole.dartlane.analytics.AnalyticsEvents
import com.postpole.dartlane.analytics.AnalyticsParams
import com.postpole.dartlane.billing.BillingMessage
import com.postpole.dartlane.billing.BillingRepository
import com.postpole.dartlane.billing.ProductIds
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Where the Pro screen was opened from. Only these values (and `auto_*` ones) are ever logged. */
object ProTrigger {
    const val SETTINGS = "settings"
    const val THEME_LOCKED = "theme_locked"
    const val EXPERT_LOCKED = "expert_locked"
    const val ARG = "trigger"
    private const val AUTO_PREFIX = "auto_"

    /** [raw] if it is a known trigger, otherwise [SETTINGS]; analytics params stay enums, never free text. */
    fun sanitize(raw: String?): String = when {
        raw == SETTINGS || raw == THEME_LOCKED || raw == EXPERT_LOCKED -> raw
        raw != null && raw.startsWith(AUTO_PREFIX) && raw.length <= MAX_LENGTH &&
            raw.all { it.isLowerCase() || it == '_' } -> raw
        else -> SETTINGS
    }

    private const val MAX_LENGTH = 40
}

@HiltViewModel
class ProViewModel @Inject constructor(
    private val billing: BillingRepository,
    private val analytics: Analytics,
    savedStateHandle: SavedStateHandle,
    private val prompts: ProPromptSignals = NoProPromptSignals,
) : ViewModel() {
    /** Where the screen was opened from; logged on `pro_screen_view`, `purchase_started` and `purchase`. */
    val trigger: String = ProTrigger.sanitize(savedStateHandle.get<String>(ProTrigger.ARG))

    val isPro: StateFlow<Boolean> = billing.isPro
    val price: StateFlow<String?> = billing.price(ProductIds.PRO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val pending: StateFlow<Boolean> = billing.pending(ProductIds.PRO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val productUnavailable: StateFlow<Boolean> = billing.unavailable(ProductIds.PRO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val messages: Flow<BillingMessage> = billing.messages

    init {
        analytics.logEvent(AnalyticsEvents.PRO_SCREEN_VIEW, mapOf(AnalyticsParams.TRIGGER to trigger))
        // A hard gate is not an automatic prompt, but it keeps the automatic ones quiet for 48 h.
        if (trigger == ProTrigger.THEME_LOCKED || trigger == ProTrigger.EXPERT_LOCKED) {
            viewModelScope.launch {
                try {
                    prompts.onHardGateShown()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    runCatching { analytics.recordNonFatal(e) }
                }
            }
        }
    }

    fun buy(activity: Activity) {
        try {
            billing.launchPurchase(activity, ProductIds.PRO, trigger)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The repository guards its gateway; this is the screen-level backstop (the button does nothing).
            runCatching { analytics.recordNonFatal(e) }
        }
    }

    fun restore() {
        viewModelScope.launch {
            try {
                billing.restore()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                runCatching { analytics.recordNonFatal(e) }
            }
        }
    }
}
