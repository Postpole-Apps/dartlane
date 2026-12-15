package com.postpole.dartlane.ads

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Duration

class ProPromptDeferralTest {
    @get:Rule val tmp = TemporaryFolder()
    private var harness: PromptHarness? = null

    @After fun tearDown() {
        harness?.close()
    }

    /** Fired in session 1 (nothing can show), then waits. */
    private fun firedInSession1(): PromptHarness {
        val h = PromptHarness(tmp.root).also { harness = it }
        runBlocking {
            h.sessions.onForeground()
            h.coordinator.onFirstClear(30)
        }
        return h
    }

    /** Two more sessions (each after 30 min or more away); [total] is the time since the milestone fired. */
    private suspend fun laterSession(h: PromptHarness, total: Duration) {
        h.sessions.onBackground()
        h.advance(total.minusHours(1))
        h.sessions.onForeground() // session 2
        h.sessions.onBackground()
        h.advance(Duration.ofHours(1))
        h.sessions.onForeground() // session 3
    }

    @Test fun firedAtT_shownAt6d23h() = runBlocking {
        val h = firedInSession1()
        assertNull(h.coordinator.evaluate(RestPoint.CLEARED, h.coordinator.context())) // session 1
        laterSession(h, Duration.ofDays(6).plusHours(23))
        assertEquals(3, h.sessions.sessionNumber)
        val shown = h.coordinator.evaluate(RestPoint.CLEARED, h.coordinator.context())
        assertNotNull(shown)
        assertEquals(PromptSurface.SHEET, shown?.surface)
    }

    @Test fun firedAtT_isDroppedAt7dPlus1min() = runBlocking {
        val h = firedInSession1()
        laterSession(h, Duration.ofDays(7).plusMinutes(1))
        assertNull(h.coordinator.evaluate(RestPoint.CLEARED, h.coordinator.context()))
        assertTrue(h.store.state().pending.isEmpty())
        // Nothing comes back later: the milestone is done for good.
        h.advance(Duration.ofDays(30))
        assertNull(h.coordinator.evaluate(RestPoint.CLEARED, h.coordinator.context()))
        h.coordinator.onFirstClear(31)
        assertTrue(h.store.state().pending.isEmpty())
    }

    @Test fun thePolicyDropsAfter7dAndNotBefore() {
        val policy = ProPromptPolicy()
        val ctx = allowingContext()
        val fired = NOON
        val state = ProPromptState(pending = listOf(pendingMilestone(fired)))
        fun at(d: Duration) = policy.evaluate(RestPoint.CLEARED, ctx, state, ProPromptConfig(), fired.plus(d)).action
        assertEquals(ProPromptAction.SHOW, at(Duration.ofDays(6).plusHours(23)))
        assertEquals(ProPromptAction.SHOW, at(Duration.ofDays(7)))
        assertEquals(ProPromptAction.DROP, at(Duration.ofDays(7).plusMinutes(1)))
    }

    @Test fun aNewerChapter_getsAFreshSevenDays() = runBlocking {
        val h = PromptHarness(tmp.root).also { harness = it }
        h.sessions.onForeground()
        h.coordinator.onChapterComplete(1)
        h.advance(Duration.ofDays(6))
        h.coordinator.onChapterComplete(2)
        h.advance(Duration.ofDays(2))
        val pending = h.store.state().pending.single()
        assertEquals(2, pending.chapter)
        assertTrue(Duration.between(pending.firedAt, h.clock.instant()) < Duration.ofDays(7))
    }
}
