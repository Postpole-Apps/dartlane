package com.postpole.dartlane.data

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.postpole.dartlane.engine.CHAIN
import com.postpole.dartlane.engine.Track
import com.postpole.dartlane.engine.board
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class EraseProgressTest {
    private lateinit var env: ProgressTestEnv
    private val keptKey = stringPreferencesKey("theme_mode")

    @Before fun setUp() {
        env = ProgressTestEnv()
    }

    @After fun tearDown() {
        env.close()
    }

    private fun allowance() =
        HintAllowance(env.dataStore, env.clock, object : HintConfig { override val freePerDay = 3 }) { ZoneOffset.UTC }

    @Test fun eraseAll_clearsResultsSavedGameAndHintsButKeepsOtherKeys() = runBlocking {
        env.progress.recordClear(1, taps = 5, bumps = 0, hints = 0)
        env.progress.recordClear(2, taps = 5, bumps = 0, hints = 0, track = Track.EXPERT)
        env.progress.saveGame(3, playedState(board(CHAIN), 1), 0)
        val hints = allowance()
        val before = hints.remainingToday.first()
        assertTrue(hints.consume())
        hints.grantOne()
        assertEquals(before, hints.remainingToday.first())
        env.dataStore.edit { it[keptKey] = "DARK" }

        env.progress.eraseAll()

        assertTrue(env.progress.allResults().isEmpty())
        assertTrue(env.progress.allResults(Track.EXPERT).isEmpty())
        assertNull(env.progress.rawSavedGame())
        assertNull(env.progress.rawSavedGame(Track.EXPERT))
        assertEquals(1, env.progress.currentLevel.first())
        assertEquals(before, hints.remainingToday.first())
        assertEquals("DARK", env.dataStore.data.first()[keptKey])
    }

    @Test fun exportAfterErase_roundTrips() = runBlocking {
        env.progress.recordClear(1, taps = 5, bumps = 0, hints = 0)
        env.progress.saveGame(2, playedState(board(CHAIN), 1), 0)
        env.progress.eraseAll()

        val out = ByteArrayOutputStream().also { env.backup.exportJson(it) }.toString(Charsets.UTF_8)
        assertTrue(out, out.contains(""""results":[]""") && out.endsWith(""""savedGame":null}"""))

        val other = ProgressTestEnv()
        try {
            assertEquals(0, other.backup.importJson(ByteArrayInputStream(out.toByteArray())))
            assertTrue(other.progress.allResults().isEmpty())
            assertNull(other.progress.rawSavedGame())
        } finally {
            other.close()
        }
    }
}
