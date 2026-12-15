package com.postpole.dartlane.ui

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.postpole.dartlane.R
import com.postpole.dartlane.ads.DismissMethod
import com.postpole.dartlane.ads.PromptTrigger
import com.postpole.dartlane.ui.pro.ProPromptCard
import com.postpole.dartlane.ui.pro.ProPromptSheet
import com.postpole.dartlane.ui.theme.DartlaneTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class ProPromptUiTest {
    @get:Rule val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun str(id: Int, vararg args: Any) = context.getString(id, *args)

    private val dismissals = mutableListOf<DismissMethod>()
    private var ctas = 0

    private fun sheet(price: String? = "FAKE-PRICE", fontScale: Float = 1f) {
        rule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                DartlaneTheme(darkTheme = false) {
                    ProPromptSheet(threshold = 30, price = price, onCta = { ctas++ }, onDismiss = { dismissals += it })
                }
            }
        }
    }

    private fun card(trigger: PromptTrigger, price: String? = "FAKE-PRICE", fontScale: Float = 1f, dark: Boolean = false) {
        rule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                DartlaneTheme(darkTheme = dark) {
                    ProPromptCard(trigger, price, onCta = { ctas++ }, onDismiss = { dismissals += it })
                }
            }
        }
    }

    @Test fun sheet_closeAndNotNow_areAtLeast48dp_andReportTheirMethod() {
        sheet()
        val close = rule.onNodeWithContentDescription(str(R.string.pro_prompt_close))
        close.assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        close.performClick()
        // The body scrolls inside the small test window, so bring the button into view before tapping.
        scrollTo(str(R.string.pro_prompt_not_now))
        rule.onNodeWithText(str(R.string.pro_prompt_not_now)).assertHeightIsAtLeast(48.dp)
        rule.onNodeWithText(str(R.string.pro_prompt_not_now)).performClick()
        assertEquals(listOf(DismissMethod.CLOSE, DismissMethod.NOT_NOW), dismissals)
    }

    @Test fun sheet_showsTheTitleFromTheThreshold_andThePriceFromPlay() {
        sheet()
        rule.onNodeWithText(context.resources.getQuantityString(R.plurals.pro_prompt_sheet_title, 30, 30)).assertExists()
        rule.onNodeWithText(str(R.string.pro_prompt_preview_themes)).assertExists()
        rule.onNodeWithText(str(R.string.pro_one_time)).assertExists()
        scrollTo(str(R.string.pro_buy, "FAKE-PRICE"))
        rule.onNodeWithText(str(R.string.pro_buy, "FAKE-PRICE")).assertHeightIsAtLeast(56.dp).performClick()
        assertEquals(1, ctas)
    }

    private fun scrollTo(text: String) {
        rule.onNode(hasScrollAction()).performScrollToNode(hasText(text))
    }

    @Test fun sheet_withoutAPrice_usesTheNoPriceLabel() {
        sheet(price = null)
        rule.onNodeWithText(str(R.string.pro_cta_no_price)).assertExists()
    }

    @Test fun sheet_scrollsAtFontScale2() {
        sheet(fontScale = 2f)
        rule.onNode(hasScrollAction()).assertExists()
        rule.onNode(hasScrollAction()).performScrollToNode(hasText(str(R.string.pro_prompt_not_now)))
        rule.onNodeWithText(str(R.string.pro_prompt_not_now)).assertIsDisplayed()
    }

    @Test fun card_chapterCopy_closeAndNotNow_areAtLeast48dp() {
        card(PromptTrigger.CHAPTER_COMPLETE)
        rule.onNodeWithText(str(R.string.pro_card_chapter_title)).assertExists()
        rule.onNodeWithText(str(R.string.pro_card_chapter_body)).assertExists()
        rule.onNodeWithContentDescription(str(R.string.pro_prompt_close)).assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        rule.onNodeWithText(str(R.string.pro_prompt_not_now)).assertHeightIsAtLeast(48.dp)
        rule.onNodeWithText(str(R.string.pro_buy, "FAKE-PRICE")).assertHeightIsAtLeast(48.dp).performClick()
        rule.onNodeWithText(str(R.string.pro_prompt_not_now)).performClick()
        rule.onNodeWithContentDescription(str(R.string.pro_prompt_close)).performClick()
        assertEquals(1, ctas)
        assertEquals(listOf(DismissMethod.NOT_NOW, DismissMethod.CLOSE), dismissals)
    }

    @Test fun card_convertedMilestone_usesTheAppNameThroughTheFormat() {
        card(PromptTrigger.CLEARS_MILESTONE, price = null)
        rule.onNodeWithText(str(R.string.pro_card_clears_title, str(R.string.app_name))).assertExists()
        rule.onNodeWithText(str(R.string.pro_card_clears_body)).assertExists()
        rule.onNodeWithText(str(R.string.pro_cta_no_price)).assertExists()
    }

    @Test fun card_hasNoLockIcon() {
        card(PromptTrigger.CHAPTER_COMPLETE)
        assertEquals(0, rule.onAllNodesWithContentDescription(str(R.string.cd_expert_locked)).fetchSemanticsNodes().size)
        assertEquals(0, rule.onAllNodesWithContentDescription("lock", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
        val source = File("src/main/kotlin/com/postpole/dartlane/ui/pro/ProPromptCard.kt")
        assertTrue("run from the app module", source.exists())
        assertFalse(source.readText().contains("Lock"))
    }

    @Test fun card_growsWithTheFontScale_inDark_withoutALineCap() {
        card(PromptTrigger.CHAPTER_COMPLETE, fontScale = 2f, dark = true)
        rule.onNodeWithText(str(R.string.pro_card_chapter_body)).assertExists()
        rule.onNodeWithText(str(R.string.pro_prompt_not_now)).assertExists()
        assertFalse(File("src/main/kotlin/com/postpole/dartlane/ui/pro/ProPromptCard.kt").readText().contains("maxLines"))
    }
}
