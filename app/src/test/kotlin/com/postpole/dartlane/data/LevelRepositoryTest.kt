package com.postpole.dartlane.data

import com.postpole.dartlane.engine.Board
import com.postpole.dartlane.engine.IntroLevels
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import com.postpole.dartlane.engine.Track
import org.junit.Assert.assertEquals
import org.junit.Test

class LevelRepositoryTest {
    private class CountingSource : LevelSource {
        val loads = AtomicInteger()
        override fun load(n: Int, track: Track): Board {
            loads.incrementAndGet()
            return IntroLevels.board(1)
        }
    }

    @Test fun secondCallIsCached() = runTest {
        val source = CountingSource()
        val repo = LevelRepository(source, Dispatchers.Unconfined)
        repo.board(5)
        repo.board(5)
        assertEquals(1, source.loads.get())
    }

    @Test fun evictsAfterSixteenDistinctLevels() = runTest {
        val source = CountingSource()
        val repo = LevelRepository(source, Dispatchers.Unconfined)
        for (n in 1..16) repo.board(n)
        assertEquals(16, source.loads.get())
        repo.board(1)
        assertEquals(16, source.loads.get())
        repo.board(17) // evicts the least recently used, level 2
        assertEquals(17, source.loads.get())
        repo.board(2)
        assertEquals(18, source.loads.get())
    }
}
