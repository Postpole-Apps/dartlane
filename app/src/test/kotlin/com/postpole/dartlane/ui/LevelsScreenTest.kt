package com.postpole.dartlane.ui

import android.content.Context
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.postpole.dartlane.R
import com.postpole.dartlane.ui.levels.LevelsContent
import com.postpole.dartlane.ui.levels.LevelsUiState
import com.postpole.dartlane.ui.theme.DartlaneTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LevelsScreenTest {
    @get:Rule val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun str(id: Int, vararg args: Any) = context.getString(id, *args)

    private var opened = mutableListOf<Int>()

    private fun show(state: LevelsUiState) {
        opened = mutableListOf()
        rule.setContent {
            DartlaneTheme(darkTheme = false) {
                LevelsContent(state = state, onOpenSettings = {}, onOpenLevel = { opened.add(it) })
            }
        }
    }

    private val fresh = LevelsUiState(currentLevel = 1, cleared = emptySet(), savedGameLevel = null)

    @Test fun freshState_showsContinueForLevelOne_andOnlyChapterOne() {
        show(fresh)
        rule.onNodeWithText(str(R.string.continue_title)).assertExists()
        rule.onNodeWithText(str(R.string.continue_level_format, 1)).assertExists()
        rule.onNodeWithText(str(R.string.continue_play)).assertExists()
        rule.onNodeWithText(str(R.string.chapter_format, 1)).assertExists()
        rule.onNodeWithText(str(R.string.chapter_format, 2)).assertDoesNotExist()
        rule.onNodeWithText("0 of 50 cleared · 0 clean").assertExists()
    }

    @Test fun savedGameForCurrentLevel_addsInProgress() {
        show(fresh.copy(savedGameLevel = 1))
        rule.onNodeWithText(
            str(R.string.continue_level_format, 1) + str(R.string.continue_in_progress),
        ).assertExists()
    }

    @Test fun tileSemantics_forAllThreeStates() {
        show(LevelsUiState(currentLevel = 3, cleared = setOf(1, 2), savedGameLevel = null))
        rule.onNodeWithContentDescription(str(R.string.cd_level_cleared, 1)).assertExists()
        rule.onNodeWithContentDescription(str(R.string.cd_level_cleared, 2)).assertExists()
        rule.onNodeWithContentDescription(str(R.string.cd_level_current, 3)).assertExists()
        rule.onNodeWithContentDescription(str(R.string.cd_level_locked, 4)).assertExists()
    }

    @Test fun cleanTile_sayCleanToTalkBack_otherClearedTilesDoNot() {
        show(LevelsUiState(currentLevel = 4, cleared = setOf(1, 2, 3), savedGameLevel = null, clean = setOf(1, 3)))
        rule.onNodeWithContentDescription(str(R.string.cd_level_cleared_clean, 1)).assertExists()
        rule.onNodeWithContentDescription(str(R.string.cd_level_cleared, 2)).assertExists()
        rule.onNodeWithContentDescription(str(R.string.cd_level_cleared_clean, 3)).assertExists()
        rule.onNodeWithContentDescription(str(R.string.cd_level_current, 4)).assertExists()
    }

    @Test fun chapterHeader_showsCleanCount() {
        show(LevelsUiState(currentLevel = 4, cleared = setOf(1, 2, 3), savedGameLevel = null, clean = setOf(1, 3)))
        rule.onNodeWithText("3 of 50 cleared · 2 clean").assertExists()
    }

    @Test fun chapterHeader_cleanCountZero() {
        show(fresh)
        rule.onNodeWithText("0 of 50 cleared · 0 clean").assertExists()
    }

    @Test fun lockedTile_hasNoClickAction_othersOpenTheLevel() {
        show(LevelsUiState(currentLevel = 3, cleared = setOf(1, 2), savedGameLevel = null))
        rule.onNodeWithContentDescription(str(R.string.cd_level_locked, 4)).assertHasNoClickAction()
        rule.onNodeWithContentDescription(str(R.string.cd_level_locked, 4)).performClick()
        assertTrue(opened.isEmpty())

        rule.onNodeWithContentDescription(str(R.string.cd_level_cleared, 1)).assertHasClickAction().performClick()
        rule.onNodeWithContentDescription(str(R.string.cd_level_current, 3)).assertHasClickAction().performClick()
        rule.onNodeWithText(str(R.string.continue_play)).performClick()
        assertEquals(listOf(1, 3, 3), opened)
    }

    @Test fun afterTwelveLevels_continuePointsAtThirteen() {
        show(LevelsUiState(currentLevel = 13, cleared = (1..12).toSet(), savedGameLevel = null))
        // The grid scrolls to the current tile on open, so the Continue card starts off screen.
        rule.onNodeWithContentDescription(str(R.string.cd_level_current, 13)).assertExists()
        rule.onNode(hasScrollAction()).performScrollToIndex(0)
        rule.onNodeWithText(str(R.string.continue_level_format, 13)).assertExists()
        rule.onNodeWithText("12 of 50 cleared · 0 clean").assertExists()
    }

    @Test fun chaptersAction_opensSheet_andSelectingARowDismissesIt() {
        show(LevelsUiState(currentLevel = 120, cleared = (1..119).toSet(), savedGameLevel = null))
        rule.onNodeWithText(str(R.string.chapters_sheet_title)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.chapters_action)).performClick()
        rule.onNodeWithText(str(R.string.chapters_sheet_title)).assertExists()
        rule.onNodeWithText(str(R.string.chapters_current_level)).assertExists()
        fun row(n: Int) = rule.onNode(hasText(str(R.string.chapter_format, n)) and hasClickAction())
        row(3).assertExists()
        row(4).assertDoesNotExist()
        row(1).performClick()
        rule.waitForIdle()
        rule.onNodeWithText(str(R.string.chapters_sheet_title)).assertDoesNotExist()
        assertTrue(opened.isEmpty())
    }

    @Test fun everyTileAndButtonIsAtLeast48dp() {
        show(LevelsUiState(currentLevel = 3, cleared = setOf(1, 2), savedGameLevel = null))
        listOf(
            str(R.string.cd_level_cleared, 1),
            str(R.string.cd_level_current, 3),
            str(R.string.cd_level_locked, 4),
            str(R.string.cd_settings),
        ).forEach {
            rule.onNodeWithContentDescription(it).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        }
        rule.onNodeWithText(str(R.string.continue_play)).assertHeightIsAtLeast(48.dp)
        // Every clickable node on screen (the Play button and the open tiles) is 48 dp or more.
        rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().forEach {
            assertTrue(it.size.height >= 48 && it.size.width >= 48)
        }
    }
}
