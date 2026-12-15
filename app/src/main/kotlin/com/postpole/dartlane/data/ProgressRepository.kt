package com.postpole.dartlane.data

import com.postpole.dartlane.engine.GameState
import com.postpole.dartlane.engine.MAX_LEVEL
import com.postpole.dartlane.engine.Rules
import com.postpole.dartlane.engine.TapOutcome
import com.postpole.dartlane.engine.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

/** Removes all progress from this device. */
fun interface ProgressEraser {
    suspend fun eraseAll()
}

/** A restored game plus the hint count that was saved with it. */
data class LoadedGame(val state: GameState, val hints: Int)

/** One track's results table, seen through [LevelResult]. */
private class TrackResults(
    val observeAll: Flow<List<LevelResult>>,
    val maxCleared: Flow<Int?>,
    val get: suspend (Int) -> LevelResult?,
    val upsert: suspend (LevelResult) -> Unit,
)

@Singleton
class ProgressRepository @Inject constructor(
    private val dao: LevelResultDao,
    private val expertDao: ExpertResultDao,
    private val store: ProgressStore,
    private val levels: LevelRepository,
    private val clock: Clock,
) : GameProgress, ProgressEraser {
    private val writeLock = Mutex()

    private val main = TrackResults(dao.observeAll(), dao.maxCleared(), dao::get, dao::upsert)
    private val expert = TrackResults(
        expertDao.observeAll().map { rows -> rows.map { it.toLevelResult() } },
        expertDao.maxCleared(),
        { level -> expertDao.get(level)?.toLevelResult() },
        { result -> expertDao.upsert(result.toExpertResult()) },
    )

    private fun table(track: Track) = if (track == Track.EXPERT) expert else main

    /** The highest playable level of [track]: one past the highest cleared, clamped to `1..MAX_LEVEL`. */
    fun currentLevelFor(track: Track): Flow<Int> =
        table(track).maxCleared.map { ((it ?: 0) + 1).coerceIn(1, MAX_LEVEL) }

    /** The main track's [currentLevelFor]. */
    val currentLevel: Flow<Int> = currentLevelFor(Track.MAIN)

    fun resultsFor(track: Track): Flow<List<LevelResult>> = table(track).observeAll

    /** The main track's results. */
    val results: Flow<List<LevelResult>> = resultsFor(Track.MAIN)

    /** The level of [track]'s stored saved game, or null when none (or an unreadable one) exists. */
    fun savedGameLevelFor(track: Track): Flow<Int?> =
        store.savedGame(track).map { SavedGameCodec.parse(it)?.level }

    /** The main track's [savedGameLevelFor]. */
    val savedGameLevel: Flow<Int?> = savedGameLevelFor(Track.MAIN)

    fun isUnlocked(level: Int, currentLevel: Int): Boolean = level <= currentLevel

    suspend fun isUnlocked(level: Int): Boolean = level <= currentLevel.first()

    override suspend fun isCleared(level: Int, track: Track): Boolean = table(track).get(level) != null

    override suspend fun clearedLevels(track: Track): Set<Int> =
        table(track).observeAll.first().mapTo(HashSet()) { it.level }

    override suspend fun recordClear(level: Int, taps: Int, bumps: Int, hints: Int, track: Track) {
        writeLock.withLock {
            val table = table(track)
            val incoming = LevelResult(level, clock.millis(), taps, bumps, hints)
            val existing = table.get(level)
            if (existing == null) {
                table.upsert(incoming)
            } else if (incoming.isBetterRunThan(existing)) {
                table.upsert(incoming.copy(firstClearedAt = existing.firstClearedAt))
            }
            if (SavedGameCodec.parse(store.currentSavedGame(track))?.level == level) store.clearSavedGame(track)
        }
    }

    /**
     * Deletes every cleared level (both tracks), both saved games and the hint allowance. Settings and
     * the Pro entitlement cache are not touched.
     */
    override suspend fun eraseAll() {
        writeLock.withLock {
            dao.deleteAll()
            expertDao.deleteAll()
            store.eraseProgress()
        }
    }

    /** Merges [incoming] results using the "better run wins, earlier first clear kept" rule. */
    suspend fun mergeResults(incoming: List<LevelResult>, track: Track = Track.MAIN) {
        writeLock.withLock {
            val table = table(track)
            for (result in incoming) {
                val existing = table.get(result.level)
                table.upsert(existing?.mergedWith(result) ?: result)
            }
        }
    }

    suspend fun allResults(track: Track = Track.MAIN): List<LevelResult> = table(track).observeAll.first()

    suspend fun rawSavedGame(track: Track = Track.MAIN): String? = store.currentSavedGame(track)

    /** Stores [raw] as the saved game only if none exists. Returns whether it was stored. */
    suspend fun importSavedGameIfAbsent(raw: String, track: Track = Track.MAIN): Boolean = writeLock.withLock {
        if (store.currentSavedGame(track) != null) return@withLock false
        store.setSavedGame(raw, track)
        true
    }

    /** Replaces any previous save. Starting another level keeps the old save until this is called. */
    override suspend fun saveGame(level: Int, state: GameState, hints: Int, track: Track) {
        val raw = SavedGameCodec.encode(
            SavedGameData(level, state.exitOrder, state.taps, state.bumps, state.undos, hints),
        )
        writeLock.withLock { store.saveGame(raw, level, track) }
    }

    suspend fun loadGame(level: Int, track: Track = Track.MAIN): GameState? = loadSavedGame(level, track)?.state

    /**
     * Replays the saved exit order on the level's board. Null when nothing is saved for [level]
     * (a save for another level is kept). A string that doesn't parse, or whose replay contains a
     * tap that isn't an exit, is discarded.
     */
    override suspend fun loadSavedGame(level: Int, track: Track): LoadedGame? {
        val raw = store.currentSavedGame(track) ?: return null
        val data = SavedGameCodec.parse(raw)
        if (data == null) {
            discard(raw, track)
            return null
        }
        if (data.level != level) return null
        var state = GameState.start(levels.board(level, track))
        for (id in data.exitOrder) {
            val (next, outcome) = Rules.tap(state, id)
            if (outcome !is TapOutcome.Exit) {
                discard(raw, track)
                return null
            }
            state = next
        }
        return LoadedGame(state.copy(taps = data.taps, bumps = data.bumps, undos = data.undos), data.hints)
    }

    private suspend fun discard(raw: String, track: Track) {
        writeLock.withLock { if (store.currentSavedGame(track) == raw) store.clearSavedGame(track) }
    }
}
