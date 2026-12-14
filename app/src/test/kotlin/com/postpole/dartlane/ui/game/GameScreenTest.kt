package com.postpole.dartlane.ui.game

import android.content.Context
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.postpole.dartlane.R
import com.postpole.dartlane.engine.CHAIN
import com.postpole.dartlane.engine.board
import com.postpole.dartlane.ui.theme.DartlaneTheme
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GameScreenTest {
    @get:Rule val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun str(id: Int, vararg args: Any) = context.getString(id, *args)

    private val chain = board(CHAIN)

    private fun state(
        taps: Int = 0,
        bumps: Int = 0,
        level: Int = 3,
        cleared: Boolean = false,
        hasNext: Boolean = true,
        remaining: Set<Int> = setOf(1, 2, 3, 4),
    ) = GameUiState(
        level = level,
        board = chain,
        remaining = remaining,
        taps = taps,
        bumps = bumps,
        canUndo = taps > bumps && !cleared,
        canRestart = taps > 0 && !cleared,
        cleared = cleared,
        hasNext = hasNext,
        lastResult = TapResult.None,
        reviewRequested = false,
    )

    private var restarts = 0
    private val tapped = mutableListOf<Int>()

    private fun show(state: GameUiState) {
        restarts = 0
        tapped.clear()
        rule.setContent {
            DartlaneTheme(darkTheme = false) {
                GameContent(
                    level = state.level,
                    state = state,
                    effects = emptyFlow(),
                    reducedMotion = true,
                    onBack = {},
                    onTap = { tapped.add(it) },
                    onUndo = {},
                    onRestart = { restarts++ },
                    onNext = {},
                    onLevels = {},
                )
            }
        }
    }

    @Test fun loadFailure_showsErrorWithAWayBack() {
        var backs = 0
        rule.setContent {
            DartlaneTheme(darkTheme = false) {
                GameContent(
                    level = 3,
                    state = null,
                    effects = emptyFlow(),
                    reducedMotion = true,
                    onBack = { backs++ },
                    onTap = {},
                    onUndo = {},
                    onRestart = {},
                    onNext = {},
                    onLevels = {},
                    loadFailed = true,
                )
            }
        }
        rule.onNodeWithText(str(R.string.game_load_error)).assertExists()
        rule.onNodeWithText(str(R.string.game_load_error_back)).performClick()
        assertEquals(1, backs)
    }

    @Test fun undoAndRestart_areAtLeast48dp() {
        show(state(taps = 2))
        rule.onNodeWithText(str(R.string.undo)).assertHeightIsAtLeast(48.dp).assertIsEnabled()
        rule.onNodeWithText(str(R.string.restart)).assertHeightIsAtLeast(48.dp).assertIsEnabled()
    }

    @Test fun freshBoard_disablesUndoAndRestart() {
        show(state())
        rule.onNodeWithText(str(R.string.undo)).assertIsNotEnabled()
        rule.onNodeWithText(str(R.string.restart)).assertIsNotEnabled()
    }

    @Test fun everyDart_hasTheDescriptionFormat() {
        show(state())
        fun cd(dir: Int, length: Int, row: Int, column: Int) =
            str(R.string.cd_dart_format, str(dir), length, row, column)
        rule.onNodeWithContentDescription(cd(R.string.dir_right, 2, 1, 1)).assertExists()
        rule.onNodeWithContentDescription(cd(R.string.dir_down, 2, 1, 4)).assertExists()
        rule.onNodeWithContentDescription(cd(R.string.dir_left, 2, 4, 3)).assertExists()
        rule.onNodeWithContentDescription(cd(R.string.dir_up, 1, 3, 2)).assertExists()
    }

    @Test fun exitedDarts_haveNoNode_andActivatingOneTapsIt() {
        show(state(taps = 1, remaining = setOf(1, 2, 4)))
        rule.onNodeWithContentDescription(str(R.string.cd_dart_format, str(R.string.dir_left), 2, 4, 3))
            .assertDoesNotExist()
        rule.onNodeWithContentDescription(str(R.string.cd_dart_format, str(R.string.dir_up), 1, 3, 2))
            .performClick()
        assertEquals(listOf(4), tapped)
    }

    @Test fun statusRow_showsDartsAndBumps() {
        show(state(taps = 3, bumps = 1, remaining = setOf(1, 2)))
        rule.onNodeWithText("2 darts left").assertExists()
        rule.onNodeWithText("1 bump").assertExists()
    }

    @Test fun clearedCard_showsNextLevel_exceptAt9999() {
        show(state(cleared = true, taps = 5, bumps = 1, remaining = emptySet()))
        rule.onNodeWithText(str(R.string.next_level)).assertExists()
        rule.onNodeWithText(str(R.string.cleared_title_format, 3)).assertExists()
        rule.onNodeWithText("5 taps · 1 bump").assertExists()
        rule.onNodeWithText(str(R.string.cleared_clean)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.cleared_replay_hint)).assertExists()
        rule.onNodeWithText(str(R.string.cleared_replay)).assertExists()
        rule.onNodeWithText(str(R.string.back_to_levels)).assertExists()
    }

    @Test fun clearedCard_atTheLastLevel_hidesNextLevel() {
        show(state(cleared = true, level = 9_999, hasNext = false, taps = 4, remaining = emptySet()))
        rule.onNodeWithText(str(R.string.next_level)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.back_to_levels)).assertExists()
        rule.onNodeWithText(str(R.string.cleared_clean)).assertExists()
        rule.onNodeWithText(str(R.string.cleared_replay_hint)).assertDoesNotExist()
    }

    @Test fun restartWithThreeTapsOrFewer_skipsTheDialog() {
        show(state(taps = 3))
        rule.onNodeWithText(str(R.string.restart)).performClick()
        assertEquals(1, restarts)
        rule.onNodeWithText(str(R.string.restart_title)).assertDoesNotExist()
    }

    @Test fun restartWithMoreThanThreeTaps_asksFirst() {
        show(state(taps = 4))
        rule.onNodeWithText(str(R.string.restart)).performClick()
        assertEquals(0, restarts)
        rule.onNodeWithText(str(R.string.restart_title)).assertExists()
        rule.onNodeWithText(str(R.string.restart_message)).assertExists()
        rule.onNodeWithText(str(R.string.cancel)).performClick()
        assertEquals(0, restarts)
    }
}
