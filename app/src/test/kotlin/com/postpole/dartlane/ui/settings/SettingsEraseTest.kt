package com.postpole.dartlane.ui.settings

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.postpole.dartlane.R
import com.postpole.dartlane.ads.ConsentManager
import com.postpole.dartlane.ads.FakeAdsSdk
import com.postpole.dartlane.ads.FakeConsentClient
import com.postpole.dartlane.ads.RecordingAnalytics
import com.postpole.dartlane.ads.SessionTracker
import com.postpole.dartlane.billing.BillingRepository
import com.postpole.dartlane.billing.FakeGateway
import com.postpole.dartlane.data.BackupRepository
import com.postpole.dartlane.data.ProgressEraser
import com.postpole.dartlane.data.ProgressTestEnv
import com.postpole.dartlane.data.SettingsRepository
import com.postpole.dartlane.ui.theme.DartlaneTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.nio.file.Files

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SettingsEraseTest {
    @get:Rule val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val files = mutableListOf<File>()
    private lateinit var env: ProgressTestEnv

    private fun dataStore() = Files.createTempFile("settings-erase", ".preferences_pb").toFile()
        .also { it.delete(); files += it }
        .let { f -> PreferenceDataStoreFactory.create(scope = scope) { f } }

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        env = ProgressTestEnv()
    }

    @After fun tearDown() {
        Dispatchers.resetMain()
        env.close()
        scope.cancel()
        files.forEach { it.delete() }
    }

    private fun viewModel(eraser: ProgressEraser, analytics: RecordingAnalytics): SettingsViewModel {
        val store = dataStore()
        val clock = env.clock
        return SettingsViewModel(
            billing = BillingRepository(FakeGateway(), store, scope),
            settings = SettingsRepository(store),
            backup = BackupRepository(env.progress, clock),
            analytics = analytics,
            consent = ConsentManager(FakeConsentClient(), FakeAdsSdk(), analytics),
            sessions = SessionTracker(store, clock),
            eraser = eraser,
        )
    }

    @Test fun success_emitsProgressErased() = runTest {
        var calls = 0
        val vm = viewModel({ calls++ }, RecordingAnalytics())
        vm.eraseProgress()
        assertEquals(1, calls)
        assertEquals(SettingsEvent.ProgressErased, vm.events.first())
    }

    @Test fun failure_recordsNonFatalAndEmitsEraseFailed() = runTest {
        val analytics = RecordingAnalytics()
        val boom = IllegalStateException("disk full")
        val vm = viewModel({ throw boom }, analytics)
        vm.eraseProgress()
        assertEquals(SettingsEvent.EraseFailed, vm.events.first())
        assertEquals(listOf<Throwable>(boom), analytics.nonFatals.toList())
    }

    @Test fun cancellation_isRethrown_notReportedAsFailure() = runTest {
        val analytics = RecordingAnalytics()
        val vm = viewModel({ throw CancellationException("cancelled") }, analytics)
        vm.eraseProgress()
        assertTrue(analytics.nonFatals.isEmpty())
        // Nothing was emitted: a failure event would be received immediately.
        val received = vm.events.let { flow ->
            kotlinx.coroutines.withTimeoutOrNull(50) { flow.first() }
        }
        assertEquals(null, received)
    }

    private fun str(id: Int) = context.getString(id)

    private fun show(onConfirm: () -> Unit, onDismiss: () -> Unit) = rule.setContent {
        DartlaneTheme(darkTheme = false) { EraseProgressDialog(onConfirm = onConfirm, onDismiss = onDismiss) }
    }

    @Test fun dialog_showsTextAndCancelDoesNotErase() {
        var confirmed = false
        var dismissed = false
        show(onConfirm = { confirmed = true }, onDismiss = { dismissed = true })
        rule.onNodeWithText(str(R.string.erase_progress_confirm_title)).assertExists()
        rule.onNodeWithText(str(R.string.erase_progress_purchases_note)).assertExists()
        rule.onNodeWithText(str(R.string.cancel)).performClick()
        assertTrue(dismissed)
        assertFalse(confirmed)
    }

    @Test fun dialog_eraseConfirms() {
        var confirmed = false
        show(onConfirm = { confirmed = true }, onDismiss = {})
        rule.onNodeWithText(str(R.string.erase_progress_confirm_action)).performClick()
        assertTrue(confirmed)
    }
}
