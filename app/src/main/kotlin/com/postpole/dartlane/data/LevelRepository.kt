package com.postpole.dartlane.data

import com.postpole.dartlane.engine.Board
import com.postpole.dartlane.engine.Track
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Loads boards off the main thread, keeping the 16 most recently used in memory. */
class LevelRepository(
    private val source: LevelSource,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val cache = object : LinkedHashMap<Pair<Track, Int>, Board>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<Track, Int>, Board>?): Boolean =
            size > CACHE_SIZE
    }

    suspend fun board(n: Int, track: Track = Track.MAIN): Board {
        val key = track to n
        synchronized(cache) { cache[key] }?.let { return it }
        val board = withContext(dispatcher) { source.load(n, track) }
        synchronized(cache) { cache[key] = board }
        return board
    }

    private companion object {
        const val CACHE_SIZE = 16
    }
}
