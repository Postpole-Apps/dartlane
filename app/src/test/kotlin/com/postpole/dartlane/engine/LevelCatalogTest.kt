package com.postpole.dartlane.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class LevelCatalogTest {
    @Test fun chapterOf() {
        assertEquals(1, LevelCatalog.chapterOf(1))
        assertEquals(1, LevelCatalog.chapterOf(50))
        assertEquals(2, LevelCatalog.chapterOf(51))
        assertEquals(200, LevelCatalog.chapterOf(9_999))
    }

    @Test fun levelsIn() {
        assertEquals(1..50, LevelCatalog.levelsIn(1))
        assertEquals(9_951..9_999, LevelCatalog.levelsIn(200))
        assertEquals(200, LevelCatalog.chapterCount)
    }
}
