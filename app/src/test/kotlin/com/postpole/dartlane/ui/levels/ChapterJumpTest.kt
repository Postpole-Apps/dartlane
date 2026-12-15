package com.postpole.dartlane.ui.levels

import com.postpole.dartlane.engine.LevelCatalog
import com.postpole.dartlane.engine.MAX_LEVEL
import org.junit.Assert.assertEquals
import org.junit.Test

class ChapterJumpTest {
    @Test fun chapterOneOnly() {
        assertEquals(listOf(ChapterRow(1, 0, 50)), chapterRows(1, emptySet()))
    }

    @Test fun midCatalogue_listsOneThroughCurrentChapter_withCounts() {
        val rows = chapterRows(1995, (1..50).toSet() + setOf(60, 61))
        assertEquals((1..40).toList(), rows.map { it.chapter })
        assertEquals(50, rows[0].cleared)
        assertEquals(2, rows[1].cleared)
        assertEquals(0, rows[39].cleared)
    }

    @Test fun lastChapter_isListedAndNothingBeyond() {
        val rows = chapterRows(MAX_LEVEL, emptySet())
        assertEquals(LevelCatalog.chapterOf(MAX_LEVEL), rows.last().chapter)
        assertEquals(rows.size, rows.last().chapter)
    }

    @Test fun clearedCountsZeroAndFifty() {
        val rows = chapterRows(101, LevelCatalog.levelsIn(2).toSet())
        assertEquals(0, rows[0].cleared)
        assertEquals(50, rows[1].cleared)
        assertEquals(0, rows[2].cleared)
    }

    @Test fun gridIndexOfChapter_matchesExistingArithmetic() {
        assertEquals(1, gridIndexOfChapter(1))
        assertEquals(2, gridIndexOfChapter(1, leadingItems = 2))
        assertEquals(1 + 51, gridIndexOfChapter(2))
        assertEquals(1 + 51 * 39, gridIndexOfChapter(40))
    }
}
