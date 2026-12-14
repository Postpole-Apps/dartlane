package com.postpole.dartlane.ui

import android.content.Context
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.core.app.ApplicationProvider
import com.postpole.dartlane.R
import com.postpole.dartlane.ads.AdBannerSlot
import com.postpole.dartlane.ads.BannerSlotState
import com.postpole.dartlane.engine.CHAIN
import com.postpole.dartlane.engine.board
import com.postpole.dartlane.ui.game.GameContent
import com.postpole.dartlane.ui.game.GameUiState
import com.postpole.dartlane.ui.game.HintsOutSheet
import com.postpole.dartlane.ui.game.TapResult
import com.postpole.dartlane.ui.levels.LevelsContent
import com.postpole.dartlane.ui.levels.LevelsUiState
import com.postpole.dartlane.ui.theme.DartlaneTheme
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NoAdsOnGameScreenTest {
    @get:Rule val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun str(id: Int) = context.getString(id)
    private val chain = board(CHAIN)

    private fun state(cleared: Boolean) = GameUiState(
        level = 12,
        board = chain,
        remaining = if (cleared) emptySet() else setOf(1, 2, 3, 4),
        taps = 5,
        bumps = 1,
        canUndo = !cleared,
        canRestart = !cleared,
        cleared = cleared,
        hasNext = true,
        lastResult = TapResult.None,
        reviewRequested = false,
    )

    /** What a banner would look like if ads were allowed: a stand-in view, since the SDK can't run here. */
    @Composable
    private fun allowedBanner() = AdBannerSlot(
        state = BannerSlotState.LOADED,
        onLoaded = {},
        onFailed = {},
        viewFactory = { ctx, _, _ -> View(ctx) },
    )

    private fun game(cleared: Boolean, hintsOut: Boolean = false) = rule.setContent {
        DartlaneTheme(darkTheme = false) {
            GameContent(
                level = 12,
                state = state(cleared).copy(hintsOutOpen = hintsOut),
                effects = emptyFlow(),
                reducedMotion = true,
                onBack = {},
                onTap = {},
                onUndo = {},
                onRestart = {},
                onNext = {},
                onLevels = {},
                rewardedAvailable = true,
            )
        }
    }

    @Test fun gameScreen_hasNoAdNode() {
        game(cleared = false)
        assertEquals(0, rule.onAllNodesWithContentDescription(str(R.string.cd_ad)).fetchSemanticsNodes().size)
    }

    @Test fun clearedCard_hasNoAdNode() {
        game(cleared = true)
        assertEquals(0, rule.onAllNodesWithContentDescription(str(R.string.cd_ad)).fetchSemanticsNodes().size)
    }

    @Test fun hintsOutSheet_hasNoAdNode_evenWithTheRewardedOffer() {
        game(cleared = false, hintsOut = true)
        assertEquals(0, rule.onAllNodesWithContentDescription(str(R.string.cd_ad)).fetchSemanticsNodes().size)
    }

    @Test fun levelsScreen_hasTheAdNode_whenTheSlotIsShown() {
        rule.setContent {
            DartlaneTheme(darkTheme = false) {
                LevelsContent(
                    state = LevelsUiState(currentLevel = 1, cleared = emptySet(), savedGameLevel = null),
                    onOpenSettings = {},
                    onOpenLevel = {},
                    banner = { allowedBanner() },
                )
            }
        }
        rule.onNodeWithContentDescription(str(R.string.cd_ad)).assertExists()
    }

    @Test fun levelsScreen_hasNoAdNode_whenTheSlotIsHiddenOrCollapsed() {
        rule.setContent {
            DartlaneTheme(darkTheme = false) {
                LevelsContent(
                    state = LevelsUiState(currentLevel = 1, cleared = emptySet(), savedGameLevel = null),
                    onOpenSettings = {},
                    onOpenLevel = {},
                    banner = {
                        AdBannerSlot(BannerSlotState.HIDDEN, {}, {}, viewFactory = { ctx, _, _ -> View(ctx) })
                        AdBannerSlot(BannerSlotState.COLLAPSED, {}, {}, viewFactory = { ctx, _, _ -> View(ctx) })
                    },
                )
            }
        }
        assertEquals(0, rule.onAllNodesWithContentDescription(str(R.string.cd_ad)).fetchSemanticsNodes().size)
    }
}
