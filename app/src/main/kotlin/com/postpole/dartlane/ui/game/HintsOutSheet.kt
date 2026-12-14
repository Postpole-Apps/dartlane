package com.postpole.dartlane.ui.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.postpole.dartlane.R
import com.postpole.dartlane.ui.theme.Sizes

/**
 * Shown when a hint is asked for with none left today. When [rewardedAvailable] (the policy allows
 * it and an ad is loaded) the optional "Watch an ad for 1 hint" button sits above OK.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HintsOutSheet(
    onDismiss: () -> Unit,
    rewardedAvailable: Boolean = false,
    onWatchRewarded: () -> Unit = {},
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Sizes.screenMargin)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.hints_out_title), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.hints_out_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (rewardedAvailable) {
                OutlinedButton(
                    onClick = onWatchRewarded,
                    modifier = Modifier.fillMaxWidth().heightIn(min = Sizes.touchTargetMin),
                ) {
                    Text(stringResource(R.string.hint_rewarded), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.ok))
            }
        }
    }
}
