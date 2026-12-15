package com.postpole.dartlane.ui

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertWidthIsAtLeast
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NavShellTest {
    @get:Rule val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun str(id: Int) = context.getString(id)

    private fun show() = rule.setContent {
        DartlaneTheme(darkTheme = false) {
            // The real Settings screen needs Hilt; a stand-in exercises the navigation wiring.
            AppNavHost(levelsScreen = { onSettings, onLevel, _, _ ->
                // The real Levels screen needs Hilt; the stateless content shows the same UI.
                LevelsContent(
                    state = LevelsUiState(currentLevel = 1, cleared = emptySet(), savedGameLevel = null),
                    onOpenSettings = onSettings,
                    onOpenLevel = onLevel,
                )
            }, settingsScreen = { onBack, _, _ ->
                Text("settings-stub", Modifier.clickable(onClick = onBack))
            })
        }
    }

    @Test fun startsOnLevels() {
        show()
        rule.onNodeWithText(str(R.string.levels_title)).assertExists()
        rule.onNodeWithText(str(R.string.continue_title)).assertExists()
    }

    @Test fun settingsButtonIsAtLeast48dp() {
        show()
        rule.onNodeWithContentDescription(str(R.string.cd_settings)).assertWidthIsAtLeast(48.dp)
    }

    @Test fun settingsThenBackReturnsToLevels() {
        show()
        rule.onNodeWithContentDescription(str(R.string.cd_settings)).performClick()
        rule.onNodeWithText("settings-stub").assertExists()
        rule.onNodeWithText(str(R.string.levels_title)).assertDoesNotExist()
        rule.onNodeWithText("settings-stub").performClick()
        rule.onNodeWithText(str(R.string.levels_title)).assertExists()
    }
}
