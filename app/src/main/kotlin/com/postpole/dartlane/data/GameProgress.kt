package com.postpole.dartlane.data

import com.postpole.dartlane.engine.GameState

/** What the game screen needs from progress storage. [ProgressRepository] is the real one. */
interface GameProgress {
    suspend fun loadSavedGame(level: Int): LoadedGame?

    suspend fun saveGame(level: Int, state: GameState, hints: Int)

    suspend fun recordClear(level: Int, taps: Int, bumps: Int, hints: Int)

    suspend fun isCleared(level: Int): Boolean
}
