package com.postpole.dartlane.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.postpole.dartlane.R
import com.postpole.dartlane.billing.ProCatalog

/**
 * The purchases part of Settings. Remove ads is the first row. The Pro upgrade row only exists
 * while [proEnabled] ([ProCatalog.ENABLED]) is on. [removeAdsPrice] is a `formattedPrice` from Play,
 * or null while loading. [adsHidden] is true once Remove ads or Pro is owned.
 */
@Composable
fun PurchasesSection(
    adsHidden: Boolean,
    isPro: Boolean,
    removeAdsPrice: String?,
    removeAdsUnavailable: Boolean,
    onBuyRemoveAds: () -> Unit,
    onRemoveAdsShown: () -> Unit,
    onOpenPro: () -> Unit,
    onRestore: () -> Unit,
    proEnabled: Boolean = ProCatalog.ENABLED,
) {
    Column {
        Text(
            stringResource(if (proEnabled) R.string.settings_section_pro else R.string.settings_section_purchases),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 4.dp),
        )
        LaunchedEffect(adsHidden) { if (!adsHidden) onRemoveAdsShown() }
        if (adsHidden) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.remove_ads_owned)) },
                modifier = Modifier.heightIn(min = 56.dp),
            )
        } else {
            ListItem(
                headlineContent = { Text(stringResource(R.string.remove_ads)) },
                supportingContent = {
                    Text(
                        when {
                            removeAdsPrice != null -> removeAdsPrice
                            removeAdsUnavailable -> stringResource(R.string.pro_unavailable)
                            else -> stringResource(R.string.pro_loading)
                        },
                    )
                },
                modifier = Modifier
                    .heightIn(min = 56.dp)
                    .clickable(enabled = removeAdsPrice != null, onClick = onBuyRemoveAds),
            )
        }
        if (proEnabled) {
            if (isPro) {
                ListItem(headlineContent = { Text(stringResource(R.string.pro_active)) })
            } else {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.upgrade_to_pro)) },
                    modifier = Modifier.clickable(onClick = onOpenPro),
                )
            }
        }
        ListItem(
            headlineContent = { Text(stringResource(R.string.pro_restore)) },
            modifier = Modifier.heightIn(min = 56.dp).clickable(onClick = onRestore),
        )
        HorizontalDivider()
    }
}
