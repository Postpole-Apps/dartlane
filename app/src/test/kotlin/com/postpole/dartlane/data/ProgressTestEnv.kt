package com.postpole.dartlane.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.postpole.dartlane.engine.Board
import com.postpole.dartlane.engine.CHAIN
import com.postpole.dartlane.engine.GameState
import com.postpole.dartlane.engine.Rules
import com.postpole.dartlane.engine.TapOutcome
import com.postpole.dartlane.engine.Track
import com.postpole.dartlane.engine.board
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.io.File
import java.nio.file.Files
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/** A clock the test moves by hand. */
class MutableClock(var now: Long = 1_000) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId?): Clock = this
    override fun instant(): Instant = Instant.ofEpochMilli(now)
}

/** Every level uses the same small board. */
class FixedBoardSource(private val board: Board = board(CHAIN)) : LevelSource {
    override fun load(n: Int, track: Track): Board = board
}

/** In-memory Room plus a throwaway DataStore file, wired like the app. Call [close] when done. */
class ProgressTestEnv(val clock: MutableClock = MutableClock()) {
    val db: AppDatabase = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(),
        AppDatabase::class.java,
    ).allowMainThreadQueries().build()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val file: File = Files.createTempFile("progress-test", ".preferences_pb").toFile().also { it.delete() }
    val dataStore = PreferenceDataStoreFactory.create(scope = scope) { file }
    val store = ProgressStore(dataStore)
    val levels = LevelRepository(FixedBoardSource(), Dispatchers.Unconfined)
    val progress = ProgressRepository(db.levelResultDao(), db.expertResultDao(), store, levels, clock)
    val backup = BackupRepository(progress, clock)

    fun close() {
        db.close()
        scope.cancel()
        file.delete()
    }
}

/** A state on [board] after exiting [count] darts, picking any dart that can leave. */
fun playedState(board: Board, count: Int): GameState {
    var state = GameState.start(board)
    repeat(count) {
        state = state.remaining.sorted().firstNotNullOf { id ->
            Rules.tap(state, id).takeIf { (_, outcome) -> outcome is TapOutcome.Exit }?.first
        }
    }
    return state
}
