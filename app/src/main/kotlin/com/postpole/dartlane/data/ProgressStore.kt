package com.postpole.dartlane.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * The `progress` DataStore file. `saved_game` is `level;exitOrder;taps;bumps;undos;hints`
 * (see [SavedGameCodec]); `last_played_level` is the level last started.
 */
@Singleton
class ProgressStore @Inject constructor(
    @param:Named("progress") private val dataStore: DataStore<Preferences>,
) {
    val savedGame: Flow<String?> = dataStore.data.map { it[SAVED_GAME] }
    val lastPlayedLevel: Flow<Int?> = dataStore.data.map { it[LAST_PLAYED_LEVEL] }

    suspend fun currentSavedGame(): String? = savedGame.first()

    suspend fun saveGame(raw: String, level: Int) {
        dataStore.edit {
            it[SAVED_GAME] = raw
            it[LAST_PLAYED_LEVEL] = level
        }
    }

    suspend fun setSavedGame(raw: String) {
        dataStore.edit { it[SAVED_GAME] = raw }
    }

    suspend fun clearSavedGame() {
        dataStore.edit { it.remove(SAVED_GAME) }
    }

    private companion object {
        val SAVED_GAME = stringPreferencesKey("saved_game")
        val LAST_PLAYED_LEVEL = intPreferencesKey("last_played_level")
    }
}
