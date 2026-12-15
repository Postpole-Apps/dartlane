package com.postpole.dartlane.data

import com.postpole.dartlane.engine.GameState
import com.postpole.dartlane.engine.Track

/** What the game screen needs from progress storage. [ProgressRepository] is the real one. */
interface GameProgress {
    suspend fun loadSavedGame(level: Int, track: Track = Track.MAIN): LoadedGame?

    suspend fun saveGame(level: Int, state: GameState, hints: Int, track: Track = Track.MAIN)

    suspend fun recordClear(level: Int, taps: Int, bumps: Int, hints: Int, track: Track = Track.MAIN)

    suspend fun isCleared(level: Int, track: Track = Track.MAIN): Boolean

    /** Every cleared level of [track]; used for the automatic Pro prompt triggers (never logged). */
    suspend fun clearedLevels(track: Track = Track.MAIN): Set<Int> = emptySet()
}
