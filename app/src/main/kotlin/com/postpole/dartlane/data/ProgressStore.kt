package com.postpole.dartlane.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.postpole.dartlane.engine.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * The `progress` DataStore file. One saved game per track: `saved_game_main` and
 * `saved_game_expert`, each `level;exitOrder;taps;bumps;undos;hints` (see [SavedGameCodec]).
 * The pre-tracks `saved_game` key is moved to `saved_game_main` the first time it is read.
 * `last_played_level` is the level last started.
 */
@Singleton
class ProgressStore @Inject constructor(
    @param:Named("progress") private val dataStore: DataStore<Preferences>,
) {
    /** The main track's saved game; falls back to the legacy key until it has been moved. */
    val savedGame: Flow<String?> = savedGame(Track.MAIN)

    val lastPlayedLevel: Flow<Int?> = dataStore.data.map { it[LAST_PLAYED_LEVEL] }

    fun savedGame(track: Track): Flow<String?> = dataStore.data.map { prefs ->
        prefs[key(track)] ?: if (track == Track.MAIN) prefs[LEGACY_SAVED_GAME] else null
    }

    suspend fun currentSavedGame(track: Track = Track.MAIN): String? {
        if (track == Track.MAIN) moveLegacySavedGame()
        return savedGame(track).first()
    }

    suspend fun saveGame(raw: String, level: Int, track: Track = Track.MAIN) {
        dataStore.edit {
            it[key(track)] = raw
            it.remove(LEGACY_SAVED_GAME)
            if (track == Track.MAIN) it[LAST_PLAYED_LEVEL] = level
        }
    }

    suspend fun setSavedGame(raw: String, track: Track = Track.MAIN) {
        dataStore.edit {
            it[key(track)] = raw
            it.remove(LEGACY_SAVED_GAME)
        }
    }

    suspend fun clearSavedGame(track: Track = Track.MAIN) {
        dataStore.edit {
            it.remove(key(track))
            if (track == Track.MAIN) it.remove(LEGACY_SAVED_GAME)
        }
    }

    /**
     * Removes both saved games, the last-played level and the hint allowance. Other keys in the
     * file (settings, entitlement cache) are not progress and are left alone.
     */
    suspend fun eraseProgress() {
        dataStore.edit {
            it.remove(SAVED_GAME_MAIN)
            it.remove(SAVED_GAME_EXPERT)
            it.remove(LEGACY_SAVED_GAME)
            it.remove(LAST_PLAYED_LEVEL)
            it.remove(HintKeys.DAY)
            it.remove(HintKeys.USED)
            it.remove(HintKeys.BONUS)
        }
    }

    /** Moves the old `saved_game` value to `saved_game_main`; an existing main save wins. */
    private suspend fun moveLegacySavedGame() {
        if (dataStore.data.first()[LEGACY_SAVED_GAME] == null) return
        dataStore.edit {
            val legacy = it[LEGACY_SAVED_GAME] ?: return@edit
            if (it[SAVED_GAME_MAIN] == null) it[SAVED_GAME_MAIN] = legacy
            it.remove(LEGACY_SAVED_GAME)
        }
    }

    private fun key(track: Track) = if (track == Track.EXPERT) SAVED_GAME_EXPERT else SAVED_GAME_MAIN

    private companion object {
        val LEGACY_SAVED_GAME = stringPreferencesKey("saved_game")
        val SAVED_GAME_MAIN = stringPreferencesKey("saved_game_main")
        val SAVED_GAME_EXPERT = stringPreferencesKey("saved_game_expert")
        val LAST_PLAYED_LEVEL = intPreferencesKey("last_played_level")
    }
}
