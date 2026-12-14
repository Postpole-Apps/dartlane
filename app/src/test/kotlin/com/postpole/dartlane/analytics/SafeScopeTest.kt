package com.postpole.dartlane.analytics

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.postpole.dartlane.logFirstLaunch
import com.postpole.dartlane.logLaunch
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

private class FakeAnalytics : Analytics {
    val events = mutableListOf<String>()
    val nonFatals = mutableListOf<Throwable>()
    override fun logEvent(name: String, params: Map<String, Any>) { events += name }
    override fun setUserProperty(name: String, value: String?) = Unit
    override fun logScreenView(screenName: String) = Unit
    override fun recordNonFatal(throwable: Throwable) { nonFatals += throwable }
}

private class ThrowingDataStore : DataStore<Preferences> {
    override val data: Flow<Preferences> get() = throw IOException("disk full")
    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
        throw IOException("disk full")
}

@OptIn(ExperimentalCoroutinesApi::class)
class SafeScopeTest {
    @Test
    fun handler_reportsNormalExceptionOnce() = runTest {
        val analytics = FakeAnalytics()
        val scope = safeScope(analytics, StandardTestDispatcher(testScheduler))
        scope.launch { throw IOException("boom") }
        advanceUntilIdle()
        assertEquals(1, analytics.nonFatals.size)
    }

    @Test
    fun handler_ignoresCancellationException() {
        val analytics = FakeAnalytics()
        safeExceptionHandler(analytics).handleException(
            kotlin.coroutines.EmptyCoroutineContext,
            CancellationException("cancelled"),
        )
        assertTrue(analytics.nonFatals.isEmpty())
    }

    @Test
    fun launchLogic_withFailingDataStore_recordsOneNonFatalAndDoesNotThrow() = runTest {
        val analytics = FakeAnalytics()
        logFirstLaunch(analytics, ThrowingDataStore())
        assertEquals(1, analytics.nonFatals.size)
        assertTrue(AnalyticsEvents.FIRST_LAUNCH !in analytics.events)
    }

    @Test
    fun startupLaunch_withFailingDataStore_stillLogsAppOpenAndDoesNotPropagate() = runTest {
        val analytics = FakeAnalytics()
        val scope = safeScope(analytics, StandardTestDispatcher(testScheduler))
        logLaunch(analytics, ThrowingDataStore(), scope)
        advanceUntilIdle()
        assertEquals(listOf(AnalyticsEvents.APP_OPEN), analytics.events)
        assertEquals(1, analytics.nonFatals.size)
    }
}
