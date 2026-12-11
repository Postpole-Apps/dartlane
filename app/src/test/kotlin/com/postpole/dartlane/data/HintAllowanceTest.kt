package com.postpole.dartlane.data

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
import java.time.Instant
import java.time.ZoneId

class HintAllowanceTest {
    @get:Rule val tmp = TemporaryFolder()

    private val berlin = ZoneId.of("Europe/Berlin")
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val clock = MutableClock()
    private var configured = 3
    private val config = object : HintConfig {
        override fun freePerDay() = configured
    }

    @After fun tearDown() = scope.cancel()

    private fun at(localIso: String) {
        clock.now = java.time.LocalDateTime.parse(localIso).atZone(berlin).toInstant().toEpochMilli()
    }

    private fun allowance() = HintAllowance(
        PreferenceDataStoreFactory.create(scope = scope) { File(tmp.root, "progress.preferences_pb") },
        clock,
        { berlin },
        config,
    )

    @Test fun threeFreeHintsThenNone() = runBlocking {
        at("2026-03-10T09:00:00")
        val hints = allowance()
        assertEquals(3, hints.remainingNow())
        assertTrue(hints.consume())
        assertEquals(2, hints.remainingNow())
        assertTrue(hints.consume())
        assertEquals(1, hints.remainingNow())
        assertTrue(hints.consume())
        assertEquals(0, hints.remainingNow())
        assertFalse(hints.consume())
        assertEquals(0, hints.remainingNow())
    }

    @Test fun refillsAtLocalMidnight() = runBlocking {
        at("2026-03-10T09:00:00")
        val hints = allowance()
        repeat(3) { hints.consume() }
        at("2026-03-10T23:59:00")
        assertEquals(0, hints.remainingNow())
        assertFalse(hints.consume())
        at("2026-03-11T00:00:00")
        assertEquals(3, hints.remainingNow())
        assertTrue(hints.consume())
        assertEquals(2, hints.remainingNow())
    }

    @Test fun theFirstSecondOfTheDayIsStillTheOldDay() = runBlocking {
        at("2026-03-10T00:00:00")
        val hints = allowance()
        assertTrue(hints.consume())
        at("2026-03-10T23:59:59")
        assertEquals(2, hints.remainingNow())
    }

    @Test fun aZoneChangeUsesTheCurrentZone() = runBlocking {
        var zone = berlin
        val hints = HintAllowance(
            PreferenceDataStoreFactory.create(scope = scope) { File(tmp.root, "zone.preferences_pb") },
            clock,
            { zone },
            config,
        )
        clock.now = Instant.parse("2026-03-10T22:30:00Z").toEpochMilli() // 23:30 in Berlin
        repeat(3) { hints.consume() }
        assertEquals(0, hints.remainingNow())
        zone = ZoneId.of("Asia/Tokyo") // already the next day there
        assertEquals(3, hints.remainingNow())
    }

    @Test fun remoteConfigIsClamped() = runBlocking {
        at("2026-03-10T09:00:00")
        val hints = allowance()
        val expected = mapOf(-1 to 1, 0 to 1, 1 to 1, 2 to 2, 9 to 9, 10 to 10, 11 to 10, 50 to 10)
        for ((raw, clamped) in expected) {
            configured = raw
            assertEquals("config $raw", clamped, hints.remainingNow())
        }
    }

    @Test fun levelsOneToThreeAreUnlimited() {
        assertTrue(HintAllowance.isUnlimited(1))
        assertTrue(HintAllowance.isUnlimited(3))
        assertFalse(HintAllowance.isUnlimited(4))
    }
}
