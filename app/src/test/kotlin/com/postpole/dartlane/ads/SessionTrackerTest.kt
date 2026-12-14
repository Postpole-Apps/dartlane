package com.postpole.dartlane.ads

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Duration

class SessionTrackerTest {
    @get:Rule val tmp = TemporaryFolder()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val clock = MutableClock(NOON)

    @After fun tearDown() = scope.cancel()

    // One DataStore per file per process, so a "new process" is a new tracker over the same store.
    private val store by lazy { PreferenceDataStoreFactory.create(scope = scope) { File(tmp.root, "s.preferences_pb") } }

    private fun tracker() = SessionTracker(store, clock)

    private fun after(d: Duration) {
        clock.now = clock.now.plus(d)
    }

    @Test fun coldStart_isSessionOne_withNoFlags() = runBlocking {
        val t = tracker()
        assertEquals(0, t.sessionNumber)
        t.onForeground()
        assertEquals(1, t.sessionNumber)
        assertEquals(0, t.installDay)
        assertFalse(t.interstitialShownThisSession)
        assertFalse(t.proPromptShownThisSession)
    }

    @Test fun background29m59s_sameSession_30m_newSession() = runBlocking {
        val t = tracker()
        t.onForeground()
        t.onBackground()
        after(Duration.ofMinutes(29).plusSeconds(59))
        t.onForeground()
        assertEquals(1, t.sessionNumber)

        t.onBackground()
        after(Duration.ofMinutes(30))
        t.onForeground()
        assertEquals(2, t.sessionNumber)

        t.onBackground()
        after(Duration.ofMinutes(30).plusSeconds(1))
        t.onForeground()
        assertEquals(3, t.sessionNumber)
    }

    @Test fun flagsResetWithTheSession_andOnlyThen() = runBlocking {
        val t = tracker()
        t.onForeground()
        t.markInterstitialShown()
        t.markProPromptShown()
        assertTrue(t.markRemoveAdsViewed())
        assertFalse(t.markRemoveAdsViewed())
        assertTrue(t.interstitialShownThisSession)
        assertTrue(t.proPromptShownThisSession)

        // 29:59 away: the same session keeps its flags.
        t.onBackground()
        after(Duration.ofMinutes(29).plusSeconds(59))
        t.onForeground()
        assertTrue(t.interstitialShownThisSession)
        assertTrue(t.proPromptShownThisSession)
        assertFalse(t.markRemoveAdsViewed())

        // 30:00 away: a new session starts clean.
        t.onBackground()
        after(Duration.ofMinutes(30))
        t.onForeground()
        assertEquals(2, t.sessionNumber)
        assertEquals(0, t.interstitialsThisSession)
        assertFalse(t.interstitialShownThisSession)
        assertFalse(t.proPromptShownThisSession)
        assertTrue(t.markRemoveAdsViewed())
    }

    @Test fun sessionNumberIsPersisted_acrossProcesses() = runBlocking {
        val first = tracker()
        first.onForeground()
        assertEquals(1, first.storedSessionNumber())
        // A new process (a new tracker over the same file): cold start, so a new session.
        val second = tracker()
        second.onForeground()
        assertEquals(2, second.sessionNumber)
        assertEquals(2, second.storedSessionNumber())
    }

    @Test fun installDay_countsLocalDaysSinceTheFirstLaunch() = runBlocking {
        val t = tracker()
        t.onForeground()
        assertEquals(0, t.installDay)
        after(Duration.ofHours(11).plusMinutes(59)) // 23:59 the same day
        assertEquals(0, t.installDay)
        after(Duration.ofMinutes(1)) // 00:00 next day
        assertEquals(1, t.installDay)
        after(Duration.ofDays(2))
        assertEquals(3, t.installDay)
        // The first launch day survives a new process.
        val again = tracker()
        again.onForeground()
        assertEquals(3, again.installDay)
    }
}
