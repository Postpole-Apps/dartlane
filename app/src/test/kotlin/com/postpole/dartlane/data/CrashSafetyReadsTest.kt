package com.postpole.dartlane.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.postpole.dartlane.FlakyReadDataStore
import com.postpole.dartlane.ThrowingDataStore
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import com.postpole.dartlane.ThrowingGateway
import com.postpole.dartlane.ads.RecordingAnalytics
import com.postpole.dartlane.ads.NoProPromptSignals
import com.postpole.dartlane.ads.ProPromptSignals
import com.postpole.dartlane.billing.BillingRepository
import com.postpole.dartlane.billing.ProductIds
import com.postpole.dartlane.review.ReviewPolicy
import com.postpole.dartlane.ui.MainViewModel
import com.postpole.dartlane.ui.ThemeState
import com.postpole.dartlane.ui.pro.ProViewModel
import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** Settings reads, the review policy and the activity/Pro view models survive failing storage and billing. */
@OptIn(ExperimentalCoroutinesApi::class)
class CrashSafetyReadsTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val analytics = RecordingAnalytics()

    @get:Rule val tmp = TemporaryFolder()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun settingsReads_fallBackToDefaults_andRecordNonFatals() = runTest {
        val repo = SettingsRepository(ThrowingDataStore(), analytics)
        assertEquals(ThemeMode.SYSTEM, repo.themeMode.first())
        assertFalse(repo.dynamicColor.first())
        assertTrue(repo.hapticsEnabled.first())
        assertTrue(repo.soundEnabled.first())
        assertFalse(repo.tipSeen(1).first())
        assertEquals(5, analytics.nonFatals.size)
    }

    @Test fun settingsRead_keepsObservingAfterFailedRead_soLaterWritesShow() = runTest {
        val storeScope = CoroutineScope(StandardTestDispatcher(testScheduler))
        val store = FlakyReadDataStore(
            PreferenceDataStoreFactory.create(scope = storeScope) { File(tmp.root, "s.preferences_pb") },
        )
        store.failReads = true
        val repo = SettingsRepository(store, analytics, readRetries = 3, readRetryDelayMs = 1)
        val seen = mutableListOf<ThemeMode>()
        // A foreground job: advanceUntilIdle skips the delays of backgroundScope work.
        val job = launch { repo.themeMode.collect { seen += it } }
        try {
            runCurrent()
            assertEquals(listOf(ThemeMode.SYSTEM), seen)
            store.failReads = false
            advanceUntilIdle() // the retry re-subscribes to the real store
            store.data.first() // real file IO happens off the test scheduler; wait for it
            advanceUntilIdle()
            assertEquals(listOf(ThemeMode.SYSTEM, ThemeMode.SYSTEM), seen)
            repo.setThemeMode(ThemeMode.DARK)
            advanceUntilIdle()
            assertEquals(ThemeMode.DARK, seen.last())
            assertTrue(analytics.nonFatals.isNotEmpty())
        } finally {
            job.cancel()
        }
    }

    @Test fun settingsRead_cancellationPropagates() = runTest {
        val repo = SettingsRepository(ThrowingDataStore(CancellationException("cancelled")), analytics)
        try {
            repo.themeMode.first()
            fail("CancellationException must propagate")
        } catch (e: CancellationException) {
            assertTrue(analytics.nonFatals.isEmpty())
        }
    }

    @Test fun reviewPolicy_failingStorage_meansNoPrompt_andRecordsNonFatal() = runTest {
        val policy = ReviewPolicy(ThrowingDataStore(), 1, 0, { 0L }, analytics)
        assertFalse(policy.recordPositiveAction())
        assertEquals(1, analytics.nonFatals.size)
    }

    @Test fun reviewPolicy_cancellationPropagates() = runTest {
        val policy = ReviewPolicy(ThrowingDataStore(CancellationException("cancelled")), 1, 0, { 0L }, analytics)
        try {
            policy.recordPositiveAction()
            fail("CancellationException must propagate")
        } catch (e: CancellationException) {
            assertTrue(analytics.nonFatals.isEmpty())
        }
    }

    private fun failingBilling() = BillingRepository(
        ThrowingGateway(), ThrowingDataStore(), CoroutineScope(dispatcher), log = {}, analytics = analytics,
    )

    @Test fun mainViewModel_withFailingStorage_usesDefaultTheme_andRouteGatesAreNotStuck() = runTest {
        val vm = MainViewModel(SettingsRepository(ThrowingDataStore(), analytics), failingBilling(), analytics)
        assertEquals(ThemeState(), vm.theme.value)
        assertEquals(false, vm.isPro.value)
        assertTrue(analytics.nonFatals.isNotEmpty())
    }

    @Test fun proViewModel_throwingPromptSignals_andFailingGateway_doNotCrash() = runTest {
        val gateway = ThrowingGateway().apply { connectError = IllegalStateException("connect") }
        val billing = BillingRepository(
            gateway, ThrowingDataStore(), CoroutineScope(dispatcher), log = {}, analytics = analytics,
        )
        val signals = object : ProPromptSignals by NoProPromptSignals {
            override suspend fun onHardGateShown() = throw IllegalStateException("prompts")
        }
        val vm = ProViewModel(billing, analytics, SavedStateHandle(mapOf("trigger" to "expert_locked")), signals)
        vm.restore()
        assertTrue(analytics.nonFatals.any { it.message == "prompts" })
        assertTrue(analytics.nonFatals.any { it.message == "connect" })
        // Failed refresh: the Pro screen reads "not available right now", not a permanent spinner.
        assertTrue(billing.unavailable(ProductIds.PRO).first())
    }
}
