package com.postpole.dartlane.data

import com.postpole.dartlane.engine.CHAIN
import com.postpole.dartlane.engine.GameState
import com.postpole.dartlane.engine.Rules
import com.postpole.dartlane.engine.TapOutcome
import com.postpole.dartlane.engine.board
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SavedGameTest {
    private lateinit var env: ProgressTestEnv
    private val repo get() = env.progress
    private val chain = board(CHAIN)

    @Before fun setUp() { env = ProgressTestEnv() }

    @After fun tearDown() = env.close()

    @Test fun saveThenLoad_restoresStateAndCounters() = runBlocking {
        val played = playedState(chain, 2).copy(taps = 5, bumps = 2, undos = 1)
        repo.saveGame(37, played, hints = 3)

        val loaded = repo.loadSavedGame(37)
        assertNotNull(loaded)
        assertEquals(played.remaining, loaded!!.state.remaining)
        assertEquals(played.exitOrder, loaded.state.exitOrder)
        assertEquals(5, loaded.state.taps)
        assertEquals(2, loaded.state.bumps)
        assertEquals(1, loaded.state.undos)
        assertEquals(3, loaded.hints)
        assertEquals(played, repo.loadGame(37))
    }

    @Test fun wrongLevel_isNull_andTheSaveIsKept() = runBlocking {
        repo.saveGame(37, playedState(chain, 1), 0)
        assertNull(repo.loadGame(38))
        assertEquals(37, SavedGameCodec.parse(env.store.currentSavedGame())?.level)
        assertNotNull(repo.loadGame(37))
    }

    @Test fun idThatWouldBump_isNull_andKeyCleared() = runBlocking {
        val bumpFirst = firstBumpingId()
        env.store.setSavedGame(SavedGameCodec.encode(SavedGameData(5, listOf(bumpFirst), 1, 0, 0, 0)))
        assertNull(repo.loadGame(5))
        assertNull(env.store.currentSavedGame())
    }

    @Test fun garbageText_isNull_andKeyCleared() = runBlocking {
        for (garbage in listOf("garbage", "5;x;1;0;0;0", "5;1,1;2;0;0;0", "5;;-1;0;0;0", "0;;0;0;0;0", "5;;0;0;0")) {
            env.store.setSavedGame(garbage)
            assertNull(garbage, repo.loadGame(5))
            assertNull(garbage, env.store.currentSavedGame())
        }
    }

    @Test fun startingAnotherLevel_keepsOldSaveUntilFirstTap() = runBlocking {
        val first = playedState(chain, 1)
        repo.saveGame(3, first, 0)

        // Opening level 4 loads nothing and leaves level 3's save alone.
        assertNull(repo.loadGame(4))
        assertEquals(3, repo.savedGameLevel.first())
        assertEquals(first, repo.loadGame(3))

        // The first tap on level 4 replaces it.
        repo.saveGame(4, playedState(chain, 1).copy(taps = 1), 0)
        assertNull(repo.loadGame(3))
        assertNotNull(repo.loadGame(4))
    }

    @Test fun recordClear_clearsSaveForThatLevelOnly() = runBlocking {
        repo.saveGame(3, GameState.start(chain), 0)
        repo.recordClear(2, 4, 0, 0)
        assertNotNull(env.store.currentSavedGame())
        repo.recordClear(3, 4, 0, 0)
        assertNull(env.store.currentSavedGame())
    }

    private fun firstBumpingId(): Int = chain.darts.map { it.id }.first { id ->
        val outcome = Rules.tap(GameState.start(chain), id).second
        outcome is TapOutcome.Bump
    }
}
