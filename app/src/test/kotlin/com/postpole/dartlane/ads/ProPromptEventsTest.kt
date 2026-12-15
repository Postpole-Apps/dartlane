package com.postpole.dartlane.ads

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
import com.postpole.dartlane.ui.pro.ProPromptViewModel
import com.postpole.dartlane.ui.pro.ProTrigger
import com.postpole.dartlane.ui.pro.ProViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
class ProPromptEventsTest {
    @get:Rule val tmp = TemporaryFolder()
    private val dispatcher = StandardTestDispatcher()
    private var harness: PromptHarness? = null

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() {
        Dispatchers.resetMain()
        harness?.close()
    }

    private val triggers = setOf("clears_milestone", "chapter_complete")
    private val surfaces = setOf("sheet", "card")
    private val methods = setOf("close", "not_now", "swipe")

    private fun assertEnumsOnly(events: List<Map<String, Any>>, keys: Set<String>) {
        for (params in events) {
            assertEquals(keys, params.keys)
            for ((key, value) in params) {
                assertTrue("$key=$value is not a string", value is String)
                assertNull("$key=$value is numeric", (value as String).toDoubleOrNull())
            }
            assertTrue(params["trigger"] in triggers)
            assertTrue(params["surface"] in surfaces)
            params["method"]?.let { assertTrue(it in methods) }
        }
    }

    @Test fun shownDismissedAndCta_carryOnlyEnumParams() = runBlocking {
        val h = PromptHarness(tmp.root).also { harness = it }
        h.ready()
        h.coordinator.onFirstClear(30)
        h.coordinator.evaluate(RestPoint.CLEARED, h.coordinator.context())
        h.coordinator.onDismissed(DismissMethod.CLOSE)
        h.advance(java.time.Duration.ofDays(1))
        h.sessions.onBackground()
        h.advance(java.time.Duration.ofHours(1))
        h.sessions.onForeground()
        h.coordinator.onChapterComplete(1)
        h.coordinator.onGameLeft()
        h.coordinator.evaluate(RestPoint.LEVELS, h.coordinator.context())
        h.coordinator.onCta()

        assertEnumsOnly(h.events(AnalyticsEvents.PRO_PROMPT_SHOWN), setOf("trigger", "surface"))
        assertEnumsOnly(h.events(AnalyticsEvents.PRO_PROMPT_CTA_TAP), setOf("trigger", "surface"))
        assertEnumsOnly(h.events(AnalyticsEvents.PRO_PROMPT_DISMISSED), setOf("trigger", "surface", "method"))
        assertEquals(2, h.events(AnalyticsEvents.PRO_PROMPT_SHOWN).size)
        assertEquals(1, h.events(AnalyticsEvents.PRO_PROMPT_DISMISSED).size)
        assertEquals(1, h.events(AnalyticsEvents.PRO_PROMPT_CTA_TAP).size)
    }

    @Test fun theDismissMethods_mapToTheirValues() = runBlocking {
        val expected = mapOf(
            DismissMethod.CLOSE to "close",
            DismissMethod.NOT_NOW to "not_now",
            DismissMethod.SWIPE to "swipe",
        )
        assertEquals(expected.keys, DismissMethod.entries.toSet())
        for ((method, code) in expected) {
            val dir = tmp.newFolder()
            val h = PromptHarness(dir).also { harness = it }
            h.ready()
            h.coordinator.onFirstClear(30)
            h.coordinator.evaluate(RestPoint.CLEARED, h.coordinator.context())
            h.coordinator.onDismissed(method)
            assertEquals(code, h.events(AnalyticsEvents.PRO_PROMPT_DISMISSED).single()["method"])
            h.close()
        }
    }

    @Test fun surfaceAndTriggerValues_areTheDocumentedOnes() {
        assertEquals(setOf("clears_milestone", "chapter_complete"), PromptTrigger.entries.map { it.code }.toSet())
        assertEquals(setOf("sheet", "card"), PromptSurface.entries.map { it.code }.toSet())
        assertEquals("pro_prompt_shown", AnalyticsEvents.PRO_PROMPT_SHOWN)
        assertEquals("pro_prompt_dismissed", AnalyticsEvents.PRO_PROMPT_DISMISSED)
        assertEquals("pro_prompt_cta_tap", AnalyticsEvents.PRO_PROMPT_CTA_TAP)
    }

    @Test fun theCtaTrigger_isAutoPrefixed_andReachesTheProFunnel() = runTest(dispatcher) {
        for (trigger in PromptTrigger.entries) {
            val h = PromptHarness(tmp.newFolder()).also { harness = it }
            h.ready()
            if (trigger == PromptTrigger.CLEARS_MILESTONE) h.coordinator.onFirstClear(30) else h.coordinator.onChapterComplete(1)
            h.coordinator.onGameLeft()
            val point = if (trigger == PromptTrigger.CLEARS_MILESTONE) RestPoint.CLEARED else RestPoint.LEVELS
            h.coordinator.evaluate(point, h.coordinator.context())
            val promptVm = ProPromptViewModel(h.coordinator, h.configSource)
            advanceUntilIdle()
            val opened = promptVm.onCta()
            assertEquals("auto_${trigger.code}", opened)
            assertEquals(opened, ProTrigger.sanitize(opened))

            val gateway = FakeGateway()
            val scope = CoroutineScope(dispatcher)
            val store = PreferenceDataStoreFactory.create(scope = scope) { File(tmp.newFolder(), "funnel.preferences_pb") }
            val billing = BillingRepository(gateway, store, scope, log = {}, analytics = h.analytics)
            billing.start()
            advanceUntilIdle()
            val vm = ProViewModel(billing, h.analytics, SavedStateHandle(mapOf(ProTrigger.ARG to opened)))
            advanceUntilIdle()
            vm.buy(Robolectric.buildActivity(Activity::class.java).create().get())
            gateway.updatesFlow.emit(
                PurchaseUpdate.Purchases(listOf(OwnedPurchase("tok", PurchaseStatus.PURCHASED, true, listOf(ProductIds.PRO)))),
            )
            advanceUntilIdle()
            val funnel = h.analytics.events
                .filter { it.first in setOf(AnalyticsEvents.PRO_SCREEN_VIEW, AnalyticsEvents.PURCHASE_STARTED, AnalyticsEvents.PURCHASE) }
                .map { it.first to it.second[AnalyticsParams.TRIGGER] }
            assertEquals(
                listOf(
                    AnalyticsEvents.PRO_SCREEN_VIEW to opened,
                    AnalyticsEvents.PURCHASE_STARTED to opened,
                    AnalyticsEvents.PURCHASE to opened,
                ),
                funnel,
            )
            h.close()
        }
    }
}
