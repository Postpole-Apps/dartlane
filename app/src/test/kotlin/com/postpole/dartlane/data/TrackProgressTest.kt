package com.postpole.dartlane.data

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.postpole.dartlane.engine.CHAIN
import com.postpole.dartlane.engine.GameState
import com.postpole.dartlane.engine.Track
import com.postpole.dartlane.engine.board
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TrackProgressTest {
    private lateinit var env: ProgressTestEnv

    @Before fun setUp() {
        env = ProgressTestEnv()
    }

    @After fun tearDown() = env.close()

    private val legacyKey = stringPreferencesKey("saved_game")
    private val mainKey = stringPreferencesKey("saved_game_main")
    private val expertKey = stringPreferencesKey("saved_game_expert")

    @Test fun results_areIndependentPerTrack() = runBlocking {
        val p = env.progress
        p.recordClear(1, 5, 0, 0, Track.MAIN)
        p.recordClear(2, 6, 1, 0, Track.MAIN)
        p.recordClear(1, 9, 3, 1, Track.EXPERT)

        assertTrue(p.isCleared(1, Track.MAIN))
        assertTrue(p.isCleared(2, Track.MAIN))
        assertTrue(p.isCleared(1, Track.EXPERT))
        assertFalse(p.isCleared(2, Track.EXPERT))
        assertEquals(3, p.currentLevelFor(Track.MAIN).first())
        assertEquals(2, p.currentLevelFor(Track.EXPERT).first())
        assertEquals(listOf(1, 2), p.allResults(Track.MAIN).map { it.level })
        assertEquals(listOf(LevelResult(1, 1_000, 9, 3, 1)), p.allResults(Track.EXPERT))
    }

    @Test fun savedGames_areIndependentPerTrack() = runBlocking {
        val p = env.progress
        val board = board(CHAIN)
        p.saveGame(3, GameState.start(board), hints = 0, track = Track.MAIN)
        p.saveGame(7, GameState.start(board), hints = 1, track = Track.EXPERT)

        assertNotNull(p.loadSavedGame(3, Track.MAIN))
        assertNull(p.loadSavedGame(3, Track.EXPERT))
        assertNotNull(p.loadSavedGame(7, Track.EXPERT))
        assertNull(p.loadSavedGame(7, Track.MAIN))
        assertEquals(3, p.savedGameLevelFor(Track.MAIN).first())
        assertEquals(7, p.savedGameLevelFor(Track.EXPERT).first())

        // Clearing the expert level removes only the expert save.
        p.recordClear(7, 5, 0, 0, Track.EXPERT)
        assertNull(p.savedGameLevelFor(Track.EXPERT).first())
        assertEquals(3, p.savedGameLevelFor(Track.MAIN).first())
    }

    @Test fun theOldSavedGameKey_movesToSavedGameMain() = runBlocking {
        val raw = SavedGameCodec.encode(SavedGameData(4, emptyList(), 0, 0, 0, 2))
        env.dataStore.edit { it[legacyKey] = raw }

        val loaded = env.progress.loadSavedGame(4, Track.MAIN)

        assertEquals(2, loaded?.hints)
        val prefs = env.dataStore.data.first()
        assertEquals(raw, prefs[mainKey])
        assertNull("the old key is gone", prefs[legacyKey])
        assertNull(prefs[expertKey])
        assertNull(env.progress.loadSavedGame(4, Track.EXPERT))
    }

    @Test fun anExistingMainSave_winsOverTheOldKey() = runBlocking {
        val old = SavedGameCodec.encode(SavedGameData(4, emptyList(), 0, 0, 0, 0))
        val current = SavedGameCodec.encode(SavedGameData(9, emptyList(), 0, 0, 0, 0))
        env.dataStore.edit {
            it[legacyKey] = old
            it[mainKey] = current
        }
        assertEquals(current, env.progress.rawSavedGame(Track.MAIN))
        assertNull(env.dataStore.data.first()[legacyKey])
    }

    @Test fun savingMain_dropsALeftoverOldKey() = runBlocking {
        env.dataStore.edit { it[legacyKey] = SavedGameCodec.encode(SavedGameData(4, emptyList(), 0, 0, 0, 0)) }
        env.progress.saveGame(5, GameState.start(board(CHAIN)), 0, Track.MAIN)
        val prefs = env.dataStore.data.first()
        assertNull(prefs[legacyKey])
        assertEquals(5, SavedGameCodec.parse(prefs[mainKey])?.level)
    }
}
