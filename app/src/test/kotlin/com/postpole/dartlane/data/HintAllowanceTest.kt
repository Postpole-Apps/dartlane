package com.postpole.dartlane.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.postpole.dartlane.ui.game.FakeHintBudget
import com.postpole.dartlane.ui.game.newGameViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

class HintAllowanceTest {
    @get:Rule val tmp = TemporaryFolder()

    private val berlin = ZoneId.of("Europe/Berlin")

    private class Config(override var freePerDay: Int) : HintConfig

    private class TestClock(var instant: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneId.of("Europe/Berlin")
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = instant
    }

    private fun at(text: String) = Instant.parse(text) // UTC; Berlin is +1 in winter

    private fun allowance(clock: Clock, config: HintConfig, name: String = "h.preferences_pb") = HintAllowance(
        PreferenceDataStoreFactory.create { File(tmp.root, name) },
        clock,
        config,
    ) { berlin }

    @Test fun countsDownFromThreeThenRefuses() = runBlocking {
        val a = allowance(TestClock(at("2026-12-10T10:00:00Z")), Config(3))
        assertEquals(3, a.remainingToday.first())
        assertTrue(a.consume())
        assertEquals(2, a.remainingToday.first())
        assertTrue(a.consume())
        assertEquals(1, a.remainingToday.first())
        assertTrue(a.consume())
        assertEquals(0, a.remainingToday.first())
        assertFalse(a.consume())
        assertEquals(0, a.remainingToday.first())
    }

    @Test fun grantOne_addsExactlyOneHintForToday_andNotForTomorrow() = runBlocking {
        val clock = TestClock(at("2026-12-10T10:00:00Z"))
        val a = allowance(clock, Config(3))
        repeat(3) { a.consume() }
        assertFalse(a.consume())
        a.grantOne()
        assertEquals(1, a.remainingToday.first())
        assertTrue(a.consume())
        assertFalse(a.consume())
        // The next local day starts from the plain allowance again, with no leftover bonus.
        clock.instant = at("2026-12-10T23:00:00Z")
        assertEquals(3, a.remainingToday.first())
        // A grant on a fresh day (nothing used yet) is still exactly one extra.
        a.grantOne()
        assertEquals(4, a.remainingToday.first())
    }

    @Test fun refillsAtLocalMidnight() = runBlocking {
        val clock = TestClock(at("2026-12-10T10:00:00Z"))
        val a = allowance(clock, Config(3))
        repeat(3) { a.consume() }
        // 23:59 in Berlin (22:59Z) is still the same day.
        clock.instant = at("2026-12-10T22:59:00Z")
        assertEquals(0, a.remainingToday.first())
        assertFalse(a.consume())
        // 00:00 the next day in Berlin (23:00Z).
        clock.instant = at("2026-12-10T23:00:00Z")
        assertEquals(3, a.remainingToday.first())
        assertTrue(a.consume())
        assertEquals(2, a.remainingToday.first())
    }

    @Test fun remoteValueIsClampedToOneToTen() = runBlocking {
        val clock = TestClock(at("2026-12-10T10:00:00Z"))
        val config = Config(0)
        assertEquals(1, allowance(clock, config, "a.preferences_pb").remainingToday.first())
        config.freePerDay = 50
        assertEquals(10, allowance(clock, config, "b.preferences_pb").remainingToday.first())
        config.freePerDay = -4
        assertEquals(1, allowance(clock, config, "c.preferences_pb").remainingToday.first())
        config.freePerDay = 1
        assertEquals(1, allowance(clock, config, "d.preferences_pb").remainingToday.first())
        config.freePerDay = 10
        assertEquals(10, allowance(clock, config, "e.preferences_pb").remainingToday.first())
        config.freePerDay = 11
        assertEquals(10, allowance(clock, config, "f.preferences_pb").remainingToday.first())
    }

    @Test fun usesTheCurrentZone() = runBlocking {
        val clock = TestClock(at("2026-12-10T22:30:00Z"))
        var zone = ZoneId.of("UTC")
        val a = HintAllowance(
            PreferenceDataStoreFactory.create { File(tmp.root, "z.preferences_pb") },
            clock,
            Config(3),
        ) { zone }
        repeat(3) { a.consume() }
        assertEquals(0, a.remainingToday.first())
        zone = berlin // 23:30 in Berlin is still Dec 10
        assertEquals(0, a.remainingToday.first())
        zone = ZoneId.of("Pacific/Kiritimati") // UTC+14: already Dec 11
        assertEquals(3, a.remainingToday.first())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun levelsOneToThree_neverConsume_butLevelFourDoes() {
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        try {
            runTest(dispatcher) {
                for (level in 1..4) {
                    val budget = FakeHintBudget(3)
                    val vm = newGameViewModel(level = level, hintBudget = budget)
                    advanceUntilIdle()
                    vm.onHint()
                    advanceUntilIdle()
                    assertEquals("level $level", if (level <= 3) 0 else 1, budget.consumed.get())
                    assertEquals("level $level", 3, vm.state.value!!.hintDartId)
                    assertEquals("level $level", if (level <= 3) null else 2, vm.state.value!!.hintsLeft)
                }
            }
        } finally {
            Dispatchers.resetMain()
        }
    }
}
