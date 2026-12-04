package com.postpole.dartlane.data

import com.postpole.dartlane.engine.Board
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Loads boards off the main thread, keeping the 16 most recently used in memory. */
class LevelRepository(
    private val source: LevelSource,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val cache = object : LinkedHashMap<Int, Board>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Board>?): Boolean =
            size > CACHE_SIZE
    }

    suspend fun board(n: Int): Board {
        synchronized(cache) { cache[n] }?.let { return it }
        val board = withContext(dispatcher) { source.load(n) }
        synchronized(cache) { cache[n] = board }
        return board
    }

    private companion object {
        const val CACHE_SIZE = 16
    }
}
