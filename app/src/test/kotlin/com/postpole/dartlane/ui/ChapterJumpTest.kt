package com.postpole.dartlane.ui

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.postpole.dartlane.R
import com.postpole.dartlane.ui.levels.LevelsContent
import com.postpole.dartlane.ui.levels.LevelsUiState
import com.postpole.dartlane.ui.levels.chapterRows
import com.postpole.dartlane.ui.levels.gridIndexOfChapter
import com.postpole.dartlane.ui.theme.DartlaneTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ChapterJumpTest {
    @get:Rule val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun chapterRows_chapterOneOnly() {
        val rows = chapterRows(1, emptySet())
        assertEquals(1, rows.size)
        assertEquals(0, rows[0].cleared)
        assertEquals(50, rows[0].total)
    }

    @Test fun chapterRows_midCatalogue_neverListsLockedChapters() {
        val rows = chapterRows(1_951, (1..50).toSet())
        assertEquals((1..40).toList(), rows.map { it.chapter })
        assertEquals(50, rows[0].cleared)
        assertEquals(0, rows[1].cleared)
    }

    @Test fun chapterRows_lastChapter_hasFortyNineLevels() {
        val rows = chapterRows(9_999, emptySet())
        assertEquals(200, rows.size)
        assertEquals(49, rows.last().total)
    }

    @Test fun gridIndexOfChapter_matchesLayoutArithmetic() {
        assertEquals(1, gridIndexOfChapter(1))
        assertEquals(2, gridIndexOfChapter(1, 2))
        assertEquals(1 + 51, gridIndexOfChapter(2))
        assertEquals(1 + 51 * 39, gridIndexOfChapter(40))
    }

    private fun show(state: LevelsUiState, opened: MutableList<Int>) = rule.setContent {
        DartlaneTheme(darkTheme = false) {
            LevelsContent(state = state, onOpenSettings = {}, onOpenLevel = { opened.add(it) })
        }
    }

    @Test fun chaptersAction_opensSheet_andSelectingARowDismissesIt_withoutStartingALevel() {
        val opened = mutableListOf<Int>()
        show(LevelsUiState(currentLevel = 120, cleared = (1..119).toSet(), savedGameLevel = null), opened)
        rule.onNodeWithText(context.getString(R.string.chapters_sheet_title)).assertDoesNotExist()
        rule.onNodeWithText(context.getString(R.string.chapters_action)).performClick()
        rule.onNodeWithText(context.getString(R.string.chapters_sheet_title)).assertExists()
        rule.onNodeWithText(context.getString(R.string.chapters_current_level)).assertExists()
        rule.onNodeWithText(context.getString(R.string.chapter_format, 4)).assertDoesNotExist()
        rule.onNodeWithText(context.getString(R.string.chapters_current_level)).performClick()
        rule.waitForIdle()
        rule.onNodeWithText(context.getString(R.string.chapters_sheet_title)).assertDoesNotExist()
        assertTrue(opened.isEmpty())
    }
}
