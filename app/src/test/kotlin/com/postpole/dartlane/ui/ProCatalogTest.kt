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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ProCatalogTest {
    @get:Rule val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun str(id: Int) = context.getString(id)

    @Test fun catalogIsOn() = assertTrue(ProCatalog.ENABLED)

    private fun settings(isPro: Boolean = false, adsHidden: Boolean = false, onOpenPro: () -> Unit = {}) {
        rule.setContent {
            DartlaneTheme(darkTheme = false) {
                PurchasesSection(
                    adsHidden = adsHidden,
                    isPro = isPro,
                    removeAdsPrice = "PRICE",
                    removeAdsUnavailable = false,
                    onBuyRemoveAds = {},
                    onRemoveAdsShown = {},
                    onOpenPro = onOpenPro,
                    onRestore = {},
                )
            }
        }
    }

    @Test fun settings_hasTheUpgradeRow_thatOpensPro() {
        var opened = 0
        settings(onOpenPro = { opened++ })
        rule.onNodeWithText(str(R.string.upgrade_to_pro)).performClick()
        assertEquals(1, opened)
        rule.onNodeWithText(str(R.string.settings_section_pro)).assertExists()
        rule.onNodeWithText(str(R.string.remove_ads)).assertExists()
        rule.onNodeWithText("PRICE").assertExists()
    }

    @Test fun settings_proOwnerSeesProActive_andNoUpgradeRow() {
        settings(isPro = true, adsHidden = true)
        rule.onNodeWithText(str(R.string.upgrade_to_pro)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.pro_active)).assertExists()
        rule.onNodeWithText(str(R.string.remove_ads_owned)).assertExists()
    }

    @Test fun removeAdsOwnerWithoutPro_stillSeesTheUpgradeRow() {
        settings(isPro = false, adsHidden = true)
        rule.onNodeWithText(str(R.string.remove_ads_owned)).assertExists()
        rule.onNodeWithText(str(R.string.upgrade_to_pro)).assertExists()
    }

    @Test fun proRoute_isANoOp_whileTheCatalogIsSwitchedOff() {
        var openPro: ((String) -> Unit)? = null
        rule.setContent {
            DartlaneTheme(darkTheme = false) {
                AppNavHost(
                    proEnabled = false,
                    levelsScreen = { onSettings, _, _, _ ->
                        LevelsContent(
                            state = LevelsUiState(currentLevel = 1, cleared = emptySet(), savedGameLevel = null),
                            onOpenSettings = onSettings,
                            onOpenLevel = {},
                        )
                    },
                    settingsScreen = { _, open, _ ->
                        openPro = open
                        Text("settings-stub", Modifier.clickable { open("settings") })
                    },
                )
            }
        }
        rule.onNodeWithContentDescription(str(R.string.cd_settings)).performClick()
        rule.onNodeWithText("settings-stub").performClick()
        rule.runOnIdle { openPro?.invoke("expert_locked") }
        rule.waitForIdle()
        // Still on Settings: the Pro screen never opened.
        rule.onNodeWithText("settings-stub").assertExists()
    }
}
