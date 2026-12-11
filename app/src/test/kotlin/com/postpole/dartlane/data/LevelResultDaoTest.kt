package com.postpole.dartlane.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LevelResultDaoTest {
    private lateinit var db: AppDatabase
    private lateinit var dao: LevelResultDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        dao = db.levelResultDao()
    }

    @After
    fun tearDown() = db.close()

    private fun result(level: Int, taps: Int = 5) = LevelResult(level, 100L * level, taps, 1, 0)

    @Test
    fun upsert_and_get() = runBlocking {
        assertNull(dao.get(3))
        dao.upsert(result(3))
        assertEquals(result(3), dao.get(3))
        dao.upsert(result(3, taps = 4))
        assertEquals(4, dao.get(3)?.bestTaps)
        assertEquals(listOf(3), dao.observeAll().first().map { it.level })
    }

    @Test
    fun maxCleared_isNullWhenEmpty_thenHighestLevel() = runBlocking {
        assertNull(dao.maxCleared().first())
        dao.upsert(result(2))
        dao.upsert(result(7))
        dao.upsert(result(4))
        assertEquals(7, dao.maxCleared().first())
    }

    @Test
    fun count() = runBlocking {
        assertEquals(0, dao.count().first())
        dao.upsert(result(1))
        dao.upsert(result(2))
        dao.upsert(result(2, taps = 9))
        assertEquals(2, dao.count().first())
    }
}
