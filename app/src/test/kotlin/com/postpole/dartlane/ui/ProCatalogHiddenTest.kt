package com.postpole.dartlane.ui

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.postpole.dartlane.R
import com.postpole.dartlane.billing.ProCatalog
import com.postpole.dartlane.ui.levels.LevelsContent
import com.postpole.dartlane.ui.levels.LevelsUiState
import com.postpole.dartlane.ui.settings.PurchasesSection
import com.postpole.dartlane.ui.theme.DartlaneTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ProCatalogHiddenTest {
    @get:Rule val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun str(id: Int) = context.getString(id)

    @Test fun catalogIsOff() = assertFalse(ProCatalog.ENABLED)

    private fun settings(isPro: Boolean = false, adsHidden: Boolean = false, onRestore: () -> Unit = {}) {
        rule.setContent {
            DartlaneTheme(darkTheme = false) {
                PurchasesSection(
                    adsHidden = adsHidden,
                    isPro = isPro,
                    removeAdsPrice = "PRICE",
                    removeAdsUnavailable = false,
                    onBuyRemoveAds = {},
                    onRemoveAdsShown = {},
                    onOpenPro = {},
                    onRestore = onRestore,
                )
            }
        }
    }

    @Test fun settings_hasNoUpgradeToProRow_andNoPlaceholderFeatures() {
        settings()
        rule.onNodeWithText(str(R.string.upgrade_to_pro)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.pro_active)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.pro_feature_1)).assertDoesNotExist()
        // Remove ads and Restore are still there.
        rule.onNodeWithText(str(R.string.remove_ads)).assertExists()
        rule.onNodeWithText("PRICE").assertExists()
        rule.onNodeWithText(str(R.string.pro_restore)).assertExists()
    }

    @Test fun settings_noUpgradeRow_evenForAProOwner() {
        settings(isPro = true, adsHidden = true)
        rule.onNodeWithText(str(R.string.upgrade_to_pro)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.pro_active)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.remove_ads_owned)).assertExists()
    }

    @Test fun settings_headerDoesNotSayPro() {
        settings()
        rule.onNodeWithText(str(R.string.settings_section_pro)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.settings_section_purchases)).assertExists()
    }

    @Test fun proSettingsRows_appearOnlyWhenTheCatalogIsSwitchedOn() {
        // The switch is a parameter so the "on" shape is covered too; the app always passes ProCatalog.ENABLED.
        rule.setContent {
            DartlaneTheme(darkTheme = false) {
                PurchasesSection(
                    adsHidden = false, isPro = false, removeAdsPrice = null, removeAdsUnavailable = false,
                    onBuyRemoveAds = {}, onRemoveAdsShown = {}, onOpenPro = {}, onRestore = {},
                    proEnabled = true,
                )
            }
        }
        rule.onNodeWithText(str(R.string.upgrade_to_pro)).assertExists()
    }

    @Test fun proRoute_cannotBeReachedFromSettings() {
        var onOpenPro: (() -> Unit)? = null
        rule.setContent {
            DartlaneTheme(darkTheme = false) {
                AppNavHost(
                    levelsScreen = { onSettings, _ ->
                        LevelsContent(
                            state = LevelsUiState(currentLevel = 1, cleared = emptySet(), savedGameLevel = null),
                            onOpenSettings = onSettings,
                            onOpenLevel = {},
                        )
                    },
                    settingsScreen = { _, open ->
                        onOpenPro = open
                        Text("settings-stub", Modifier.clickable(onClick = open))
                    },
                )
            }
        }
        rule.onNodeWithText(str(R.string.levels_title)).assertExists()
        // Levels -> Settings, then use the Settings entry point (tapping the stub, and calling it directly).
        rule.onNodeWithContentDescription(str(R.string.cd_settings)).performClick()
        rule.onNodeWithText("settings-stub").performClick()
        rule.runOnIdle { onOpenPro?.invoke() }
        rule.waitForIdle()
        // Still on Settings: the Pro screen never opened and nothing from it is on screen.
        rule.onNodeWithText("settings-stub").assertExists()
        rule.onNodeWithText(str(R.string.pro_features_title)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.pro_feature_1)).assertDoesNotExist()
        assertEquals(false, ProCatalog.ENABLED)
    }
}
