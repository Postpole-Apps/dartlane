package com.postpole.dartlane.data

import com.postpole.dartlane.engine.GameState
import com.postpole.dartlane.engine.MAX_LEVEL
import com.postpole.dartlane.engine.Rules
import com.postpole.dartlane.engine.TapOutcome
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

/** A restored game plus the hint count that was saved with it. */
data class LoadedGame(val state: GameState, val hints: Int)

@Singleton
class ProgressRepository @Inject constructor(
    private val dao: LevelResultDao,
    private val store: ProgressStore,
    private val levels: LevelRepository,
    private val clock: Clock,
) : GameProgress {
    private val writeLock = Mutex()

    /** The highest playable level: one past the highest cleared, clamped to `1..MAX_LEVEL`. */
    val currentLevel: Flow<Int> = dao.maxCleared().map { ((it ?: 0) + 1).coerceIn(1, MAX_LEVEL) }

    val results: Flow<List<LevelResult>> = dao.observeAll()

    /** The level of the stored saved game, or null when none (or an unreadable one) exists. */
    val savedGameLevel: Flow<Int?> = store.savedGame.map { SavedGameCodec.parse(it)?.level }

    fun isUnlocked(level: Int, currentLevel: Int): Boolean = level <= currentLevel

    suspend fun isUnlocked(level: Int): Boolean = level <= currentLevel.first()

    override suspend fun isCleared(level: Int): Boolean = dao.get(level) != null

    override suspend fun recordClear(level: Int, taps: Int, bumps: Int, hints: Int) {
        writeLock.withLock {
            val incoming = LevelResult(level, clock.millis(), taps, bumps, hints)
            val existing = dao.get(level)
            if (existing == null) {
                dao.upsert(incoming)
            } else if (incoming.isBetterRunThan(existing)) {
                dao.upsert(incoming.copy(firstClearedAt = existing.firstClearedAt))
            }
            if (SavedGameCodec.parse(store.currentSavedGame())?.level == level) store.clearSavedGame()
        }
    }

    /** Merges [incoming] results using the "better run wins, earlier first clear kept" rule. */
    suspend fun mergeResults(incoming: List<LevelResult>) {
        writeLock.withLock {
            for (result in incoming) {
                val existing = dao.get(result.level)
                dao.upsert(existing?.mergedWith(result) ?: result)
            }
        }
    }

    suspend fun allResults(): List<LevelResult> = dao.observeAll().first()

    suspend fun rawSavedGame(): String? = store.currentSavedGame()

    /** Stores [raw] as the saved game only if none exists. Returns whether it was stored. */
    suspend fun importSavedGameIfAbsent(raw: String): Boolean = writeLock.withLock {
        if (store.currentSavedGame() != null) return@withLock false
        store.setSavedGame(raw)
        true
    }

    /** Replaces any previous save. Starting another level keeps the old save until this is called. */
    override suspend fun saveGame(level: Int, state: GameState, hints: Int) {
        val raw = SavedGameCodec.encode(
            SavedGameData(level, state.exitOrder, state.taps, state.bumps, state.undos, hints),
        )
        writeLock.withLock { store.saveGame(raw, level) }
    }

    suspend fun loadGame(level: Int): GameState? = loadSavedGame(level)?.state

    /**
     * Replays the saved exit order on the level's board. Null when nothing is saved for [level]
     * (a save for another level is kept). A string that doesn't parse, or whose replay contains a
     * tap that isn't an exit, is discarded.
     */
    override suspend fun loadSavedGame(level: Int): LoadedGame? {
        val raw = store.currentSavedGame() ?: return null
        val data = SavedGameCodec.parse(raw)
        if (data == null) {
            discard(raw)
            return null
        }
        if (data.level != level) return null
        var state = GameState.start(levels.board(level))
        for (id in data.exitOrder) {
            val (next, outcome) = Rules.tap(state, id)
            if (outcome !is TapOutcome.Exit) {
                discard(raw)
                return null
            }
            state = next
        }
        return LoadedGame(state.copy(taps = data.taps, bumps = data.bumps, undos = data.undos), data.hints)
    }

    private suspend fun discard(raw: String) {
        writeLock.withLock { if (store.currentSavedGame() == raw) store.clearSavedGame() }
    }
}
