package com.postpole.dartlane.ui

import android.content.Context
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.postpole.dartlane.R
import com.postpole.dartlane.ui.pro.ProContent
import com.postpole.dartlane.ui.theme.DartlaneTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ProScreenTest {
    @get:Rule val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun str(id: Int) = context.getString(id)

    /** A made-up localized price, standing in for Play's `formattedPrice`. */
    private val fakePrice = "FAKE 12.34"

    private fun show(
        isPro: Boolean = false,
        price: String? = fakePrice,
        pending: Boolean = false,
        unavailable: Boolean = false,
        onBuy: () -> Unit = {},
        onRestore: () -> Unit = {},
    ) {
        rule.setContent {
            DartlaneTheme(darkTheme = false) {
                ProContent(
                    isPro = isPro,
                    price = price,
                    pending = pending,
                    unavailable = unavailable,
                    canLaunch = true,
                    onBack = {},
                    onBuy = onBuy,
                    onRestore = onRestore,
                )
            }
        }
    }

    @Test fun priceTextComesFromFormattedPrice() {
        show()
        rule.onNodeWithText(context.getString(R.string.pro_buy, fakePrice)).assertExists()
        rule.onNodeWithText(str(R.string.pro_cta_no_price)).assertDoesNotExist()
    }

    @Test fun noPrice_showsTheFallback_disabled() {
        show(price = null)
        rule.onNodeWithText(str(R.string.pro_cta_no_price)).assertExists().assertIsNotEnabled()
    }

    @Test fun unavailable_disablesTheButton() {
        show(price = null, unavailable = true)
        rule.onNodeWithText(str(R.string.pro_cta_no_price)).assertIsNotEnabled()
        rule.onNodeWithText(str(R.string.pro_unavailable)).assertExists()
    }

    @Test fun threeBenefitsShow_andTheOneTimeLine() {
        show()
        rule.onNodeWithText(str(R.string.pro_benefit_themes)).assertExists()
        rule.onNodeWithText(str(R.string.pro_benefit_expert)).assertExists()
        rule.onNodeWithText(str(R.string.pro_benefit_ads)).assertExists()
        rule.onNodeWithText(str(R.string.pro_one_time)).assertExists()
        rule.onNodeWithText(context.getString(R.string.pro_title, str(R.string.app_name))).assertExists()
    }

    @Test fun ctaIsAtLeast48dp_andRestoreToo() {
        show()
        rule.onNodeWithText(context.getString(R.string.pro_buy, fakePrice)).assertHeightIsAtLeast(48.dp).assertIsEnabled()
        rule.onNodeWithText(str(R.string.pro_restore)).assertHeightIsAtLeast(48.dp)
    }

    @Test fun buyAndRestoreCallBack() {
        var buys = 0
        var restores = 0
        show(onBuy = { buys++ }, onRestore = { restores++ })
        rule.onNodeWithText(context.getString(R.string.pro_buy, fakePrice)).performClick()
        rule.onNodeWithText(str(R.string.pro_restore)).performClick()
        assertEquals(1, buys)
        assertEquals(1, restores)
    }

    @Test fun owned_showsProActive_andNoBuyButton() {
        show(isPro = true)
        rule.onNodeWithText(str(R.string.pro_active)).assertExists()
        rule.onNodeWithText(context.getString(R.string.pro_buy, fakePrice)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.pro_cta_no_price)).assertDoesNotExist()
    }
}
