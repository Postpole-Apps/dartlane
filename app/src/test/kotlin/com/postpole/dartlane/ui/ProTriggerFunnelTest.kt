package com.postpole.dartlane.ui

import android.app.Activity
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import com.postpole.dartlane.analytics.AnalyticsEvents
import com.postpole.dartlane.analytics.AnalyticsParams
import com.postpole.dartlane.billing.BillingRepository
import com.postpole.dartlane.billing.FakeGateway
import com.postpole.dartlane.billing.OwnedPurchase
import com.postpole.dartlane.billing.ProductIds
import com.postpole.dartlane.billing.PurchaseStatus
import com.postpole.dartlane.billing.PurchaseUpdate
import com.postpole.dartlane.ui.game.RecordingAnalytics
import com.postpole.dartlane.ui.pro.ProTrigger
import com.postpole.dartlane.ui.pro.ProViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ProTriggerFunnelTest {
    @get:Rule val tmp = TemporaryFolder()

    private val dispatcher = StandardTestDispatcher()
    private val gateway = FakeGateway()
    private val analytics = RecordingAnalytics()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun funnel(trigger: String?): List<Pair<String, Any?>> {
        val handle = SavedStateHandle(if (trigger == null) emptyMap() else mapOf(ProTrigger.ARG to trigger))
        var events: List<Pair<String, Any?>> = emptyList()
        runTest(dispatcher) {
            val scope = CoroutineScope(dispatcher)
            val store = PreferenceDataStoreFactory.create(scope = scope) { File(tmp.root, "funnel.preferences_pb") }
            val billing = BillingRepository(gateway, store, scope, log = {}, analytics = analytics)
            billing.start()
            advanceUntilIdle()

            val vm = ProViewModel(billing, analytics, handle)
            advanceUntilIdle()
            vm.buy(Robolectric.buildActivity(Activity::class.java).create().get())
            gateway.updatesFlow.emit(
                PurchaseUpdate.Purchases(listOf(OwnedPurchase("tok", PurchaseStatus.PURCHASED, true, listOf(ProductIds.PRO)))),
            )
            advanceUntilIdle()
            events = analytics.events
                .filter { it.name in FUNNEL }
                .map { it.name to it.params[AnalyticsParams.TRIGGER] }
        }
        return events
    }

    @Test fun expertLocked_isCarriedByViewStartedAndPurchase() {
        val events = funnel(ProTrigger.EXPERT_LOCKED)
        assertEquals(
            listOf(
                AnalyticsEvents.PRO_SCREEN_VIEW to "expert_locked",
                AnalyticsEvents.PURCHASE_STARTED to "expert_locked",
                AnalyticsEvents.PURCHASE to "expert_locked",
            ),
            events,
        )
        assertEquals(listOf(ProductIds.PRO), gateway.launched)
    }

    @Test fun themeLocked_isCarriedToo() {
        assertTrue(funnel(ProTrigger.THEME_LOCKED).all { it.second == "theme_locked" })
    }

    @Test fun noOrUnknownTrigger_isLoggedAsSettings() {
        assertTrue(funnel(null).all { it.second == "settings" })
    }

    @Test fun triggerValues_areSanitised() {
        assertEquals("settings", ProTrigger.sanitize("settings"))
        assertEquals("auto_sheet_levels", ProTrigger.sanitize("auto_sheet_levels"))
        assertEquals("settings", ProTrigger.sanitize("Free text with spaces"))
        assertEquals("settings", ProTrigger.sanitize("auto_" + "x".repeat(60)))
        assertEquals("settings", ProTrigger.sanitize(null))
    }

    private companion object {
        val FUNNEL = setOf(AnalyticsEvents.PRO_SCREEN_VIEW, AnalyticsEvents.PURCHASE_STARTED, AnalyticsEvents.PURCHASE)
    }
}
