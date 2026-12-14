package com.postpole.dartlane.data

import com.postpole.dartlane.engine.MAX_LEVEL
import com.postpole.dartlane.ui.levels.levelsUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ProgressRepositoryTest {
    private lateinit var env: ProgressTestEnv
    private val repo get() = env.progress

    @Before fun setUp() { env = ProgressTestEnv() }

    @After fun tearDown() = env.close()

    @Test fun currentLevel_isOneWhenEmpty() = runBlocking {
        assertEquals(1, repo.currentLevel.first())
    }

    @Test fun currentLevel_is13AfterClearingOneToTwelve() = runBlocking {
        for (level in 1..12) repo.recordClear(level, taps = 4, bumps = 0, hints = 0)
        assertEquals(13, repo.currentLevel.first())
    }

    @Test fun currentLevel_isClampedAtMax() = runBlocking {
        repo.recordClear(MAX_LEVEL, 4, 0, 0)
        assertEquals(MAX_LEVEL, repo.currentLevel.first())
    }

    @Test fun currentLevel_justBelowMax_isMax() = runBlocking {
        repo.recordClear(MAX_LEVEL - 1, 4, 0, 0)
        assertEquals(MAX_LEVEL, repo.currentLevel.first())
    }

    @Test fun replay_fewerBumpsReplacesBest_firstClearedAtKept() = runBlocking {
        env.clock.now = 1_000
        repo.recordClear(1, taps = 9, bumps = 3, hints = 1)
        env.clock.now = 2_000
        repo.recordClear(1, taps = 12, bumps = 2, hints = 0)
        assertEquals(LevelResult(1, 1_000, 12, 2, 0), env.db.levelResultDao().get(1))
    }

    @Test fun replay_equalBumpsFewerTapsReplacesBest() = runBlocking {
        env.clock.now = 1_000
        repo.recordClear(1, taps = 9, bumps = 2, hints = 0)
        env.clock.now = 2_000
        repo.recordClear(1, taps = 8, bumps = 2, hints = 1)
        assertEquals(LevelResult(1, 1_000, 8, 2, 1), env.db.levelResultDao().get(1))
    }

    @Test fun replay_moreBumpsOrEqualRunKeepsOld() = runBlocking {
        env.clock.now = 1_000
        repo.recordClear(1, taps = 9, bumps = 2, hints = 0)
        env.clock.now = 2_000
        repo.recordClear(1, taps = 5, bumps = 3, hints = 0)
        repo.recordClear(1, taps = 9, bumps = 2, hints = 4)
        repo.recordClear(1, taps = 10, bumps = 2, hints = 4)
        assertEquals(LevelResult(1, 1_000, 9, 2, 0), env.db.levelResultDao().get(1))
    }

    @Test fun worseReplay_keepsTheCleanMarker() = runBlocking {
        repo.recordClear(1, taps = 5, bumps = 0, hints = 0)
        repo.recordClear(1, taps = 9, bumps = 4, hints = 0)
        val state = levelsUiState(repo.currentLevel.first(), repo.results.first(), null)
        assertEquals(setOf(1), state.clean)
    }

    @Test fun betterReplay_addsTheCleanMarker() = runBlocking {
        repo.recordClear(1, taps = 9, bumps = 4, hints = 0)
        assertTrue(levelsUiState(2, repo.results.first(), null).clean.isEmpty())
        repo.recordClear(1, taps = 5, bumps = 0, hints = 0)
        assertEquals(setOf(1), levelsUiState(2, repo.results.first(), null).clean)
    }

    @Test fun isUnlocked_boundaries()= runBlocking {
        for (level in 1..4) repo.recordClear(level, 4, 0, 0)
        assertTrue(repo.isUnlocked(5)) // current
        assertTrue(repo.isUnlocked(4)) // replay
        assertFalse(repo.isUnlocked(6)) // current + 1
        assertTrue(repo.isUnlocked(5, currentLevel = 5))
        assertFalse(repo.isUnlocked(6, currentLevel = 5))
    }
}
