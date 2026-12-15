package com.postpole.dartlane.ui

import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The Expert routes re-check Pro: losing it leaves Expert (navigation only, no data is touched). */
@RunWith(RobolectricTestRunner::class)
class ExpertRelockTest {
    @get:Rule val rule = createComposeRule()

    private var isPro by mutableStateOf<Boolean?>(true)

    private fun show(start: String = Routes.LEVELS) = rule.setContent {
        AppNavHost(
            isPro = isPro,
            startRoute = start,
            levelsScreen = { _, _, onExpert, _ -> Text("levels-stub", Modifier.clickable(onClick = onExpert)) },
            expertLevelsScreen = { _, onLevel -> Text("expert-levels-stub", Modifier.clickable { onLevel(3) }) },
            gameScreen = { level, _, _, _ -> Text("game-stub-$level") },
        )
    }

    @Test fun proOwnerCanEnterExpertLevelsAndGame() {
        show()
        rule.onNodeWithText("levels-stub").performClick()
        rule.onNodeWithText("expert-levels-stub").assertExists()
        rule.onNodeWithText("expert-levels-stub").performClick()
        rule.onNodeWithText("game-stub-3").assertExists()
    }

    @Test fun losingProOnExpertLevelsReturnsToLevels() {
        show()
        rule.onNodeWithText("levels-stub").performClick()
        rule.onNodeWithText("expert-levels-stub").assertExists()
        isPro = false
        rule.waitForIdle()
        rule.onNodeWithText("expert-levels-stub").assertDoesNotExist()
        rule.onNodeWithText("levels-stub").assertExists()
    }

    @Test fun losingProInsideAnExpertGameReturnsToLevels() {
        show()
        rule.onNodeWithText("levels-stub").performClick()
        rule.onNodeWithText("expert-levels-stub").performClick()
        rule.onNodeWithText("game-stub-3").assertExists()
        isPro = false
        rule.waitForIdle()
        rule.onNodeWithText("game-stub-3").assertDoesNotExist()
        rule.onNodeWithText("levels-stub").assertExists()
    }

    @Test fun restoredExpertRouteWithoutProLandsOnLevels() {
        isPro = false
        show(start = Routes.EXPERT_LEVELS)
        rule.waitForIdle()
        rule.onNodeWithText("expert-levels-stub").assertDoesNotExist()
        rule.onNodeWithText("levels-stub").assertExists()
    }

    @Test fun repurchaseOpensExpertAgain() {
        show()
        isPro = false
        rule.waitForIdle()
        isPro = true
        rule.waitForIdle()
        rule.onNodeWithText("levels-stub").performClick()
        rule.onNodeWithText("expert-levels-stub").assertExists()
    }

    @Test fun unknownProDoesNotKickAnExpertScreen() {
        isPro = null
        show(start = Routes.EXPERT_LEVELS)
        rule.waitForIdle()
        rule.onNodeWithText("expert-levels-stub").assertExists()
    }
}
