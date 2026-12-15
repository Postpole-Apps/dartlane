package com.postpole.dartlane.ui.pro

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.postpole.dartlane.R
import com.postpole.dartlane.ads.DismissMethod
import com.postpole.dartlane.ui.theme.BoardTheme
import com.postpole.dartlane.ui.theme.Sizes
import com.postpole.dartlane.ui.theme.boardColors

/**
 * The automatic `clears_milestone` sheet, shown over the cleared card. [threshold] is the Remote
 * Config number for the title, not the player's exact count. [price] is a Play `formattedPrice`.
 * Close and Not now report their own [DismissMethod]; swipe, scrim and back report SWIPE.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProPromptSheet(
    threshold: Int,
    price: String?,
    onCta: () -> Unit,
    onDismiss: (DismissMethod) -> Unit,
) {
    val maxBody = (LocalConfiguration.current.screenHeightDp * 0.85f).dp
    ModalBottomSheet(
        onDismissRequest = { onDismiss(DismissMethod.SWIPE) },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .heightIn(max = maxBody)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Sizes.screenMargin)
                .padding(bottom = Sizes.screenMargin),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    pluralStringResource(R.plurals.pro_prompt_sheet_title, threshold, threshold),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                CloseButton { onDismiss(DismissMethod.CLOSE) }
            }
            Text(
                stringResource(R.string.pro_prompt_preview_themes),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ThemeSwatches()
            BenefitRow(painterIcon = R.drawable.ic_palette, text = R.string.pro_benefit_themes)
            BenefitRow(icon = Icons.Filled.Star, text = R.string.pro_benefit_expert)
            BenefitRow(icon = Icons.Filled.Check, text = R.string.pro_benefit_ads)
            Text(
                stringResource(R.string.pro_one_time),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onCta, modifier = Modifier.fillMaxWidth().heightIn(min = Sizes.buttonHeight)) {
                Text(proCtaText(price))
            }
            TextButton(
                onClick = { onDismiss(DismissMethod.NOT_NOW) },
                modifier = Modifier.fillMaxWidth().heightIn(min = Sizes.touchTargetMin),
            ) {
                Text(stringResource(R.string.pro_prompt_not_now))
            }
        }
    }
}

/** The CTA text: `Get Pro · <formattedPrice>`, or plain `Get Pro` until Play has answered. */
@Composable
internal fun proCtaText(price: String?): String =
    if (price != null) stringResource(R.string.pro_buy, price) else stringResource(R.string.pro_cta_no_price)

/** The 48 dp close button shared by the sheet and the card. */
@Composable
internal fun CloseButton(onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(Sizes.touchTargetMin)) {
        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.pro_prompt_close))
    }
}

/** Five 48 dp swatches drawn from the board palettes (decorative; the label above names them). */
@Composable
private fun ThemeSwatches() {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    Row(
        Modifier.fillMaxWidth().clearAndSetSemantics { },
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BoardTheme.entries.forEach { theme ->
            val colors = theme.boardColors(dark)
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.boardBackground)
                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(width = 24.dp, height = 10.dp).clip(RoundedCornerShape(5.dp)).background(colors.dart))
            }
        }
    }
}
