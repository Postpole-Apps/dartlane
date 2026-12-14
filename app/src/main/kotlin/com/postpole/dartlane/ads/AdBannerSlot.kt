package com.postpole.dartlane.ads

import android.content.Context
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.postpole.dartlane.BuildConfig
import com.postpole.dartlane.R

/** Hairline on top plus the usual 50 dp banner. */
val BANNER_SLOT_HEIGHT: Dp = 51.dp

private val HAIRLINE: Dp = 1.dp

/** Creates the view that holds the ad. It reports `onLoaded` / `onFailed` once the request ends. */
typealias BannerViewFactory = (Context, onLoaded: () -> Unit, onFailed: () -> Unit) -> View

/**
 * The anchored banner at the bottom of the Levels screen: a 1 dp `outlineVariant` hairline on top
 * and a `surfaceContainer` background, [slotHeight] in total, above the gesture inset.
 * HIDDEN takes no space and makes no request; LOADING reserves the space; COLLAPSED (failure or no
 * fill) gives it back.
 */
@Composable
fun AdBannerSlot(
    state: BannerSlotState,
    onLoaded: () -> Unit,
    onFailed: () -> Unit,
    modifier: Modifier = Modifier,
    slotHeight: Dp = BANNER_SLOT_HEIGHT,
    viewFactory: BannerViewFactory = ::createBannerView,
) {
    if (state == BannerSlotState.HIDDEN || state == BannerSlotState.COLLAPSED) return
    val description = stringResource(R.string.cd_ad)
    Box(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .navigationBarsPadding()
            .height(slotHeight)
            .semantics { contentDescription = description },
    ) {
        HorizontalDivider(thickness = HAIRLINE, color = MaterialTheme.colorScheme.outlineVariant)
        AndroidView(
            factory = { context -> viewFactory(context, onLoaded, onFailed) },
            modifier = Modifier.fillMaxWidth().height(slotHeight - HAIRLINE).align(Alignment.BottomCenter),
            onRelease = { (it as? AdView)?.destroy() },
        )
    }
}

/**
 * The Levels banner as the screen uses it: asks [allowed] (from the policy), runs the
 * reserve-then-collapse states, and sizes the slot to the adaptive banner.
 */
@Composable
fun LevelsBannerSlot(allowed: Boolean, modifier: Modifier = Modifier) {
    var load by remember(allowed) { mutableStateOf(BannerLoad.LOADING) }
    val widthDp = LocalConfiguration.current.screenWidthDp
    val context = LocalContext.current
    val adSize = remember(widthDp) {
        AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, widthDp)
    }
    val adHeight = adSize.height
    AdBannerSlot(
        state = bannerSlotState(allowed, load),
        onLoaded = { load = BannerLoad.LOADED },
        onFailed = { load = BannerLoad.FAILED },
        modifier = modifier,
        slotHeight = if (adHeight > 0) HAIRLINE + adHeight.dp else BANNER_SLOT_HEIGHT,
        viewFactory = { ctx, onLoaded, onFailed -> createBannerView(ctx, onLoaded, onFailed, adSize) },
    )
}

private fun createBannerView(context: Context, onLoaded: () -> Unit, onFailed: () -> Unit): View =
    createBannerView(context, onLoaded, onFailed, AdSize.BANNER)

private fun createBannerView(context: Context, onLoaded: () -> Unit, onFailed: () -> Unit, size: AdSize): View =
    AdView(context).apply {
        setAdSize(size)
        adUnitId = BuildConfig.AD_UNIT_BANNER_LEVELS
        adListener = object : AdListener() {
            override fun onAdLoaded() = onLoaded()
            override fun onAdFailedToLoad(error: LoadAdError) = onFailed()
        }
        loadAd(AdRequestFactory.build())
    }
