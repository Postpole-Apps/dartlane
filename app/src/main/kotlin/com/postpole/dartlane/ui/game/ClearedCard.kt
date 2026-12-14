package com.postpole.dartlane.ui.game

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.postpole.dartlane.R
import com.postpole.dartlane.ui.theme.Sizes

/** Takes the place of the control bar once a level is cleared. */
@Composable
fun ClearedCard(
    level: Int,
    taps: Int,
    bumps: Int,
    hasNext: Boolean,
    onNext: () -> Unit,
    onLevels: () -> Unit,
    onReplay: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val visible = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(
        visibleState = visible,
        modifier = modifier,
        enter = slideInVertically(tween(250)) { it },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .navigationBarsPadding()
                .padding(24.dp),
        ) {
            Text(
                stringResource(R.string.cleared_title_format, level),
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                stringResource(
                    R.string.cleared_stats_format,
                    pluralStringResource(R.plurals.taps_count, taps, taps),
                    pluralStringResource(R.plurals.bumps_count, bumps, bumps),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            if (bumps == 0) {
                Text(
                    stringResource(R.string.cleared_clean),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            } else {
                Text(
                    stringResource(R.string.cleared_replay_hint),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                OutlinedButton(
                    onClick = onReplay,
                    modifier = Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = Sizes.buttonHeight),
                ) {
                    Text(stringResource(R.string.cleared_replay))
                }
            }
            if (hasNext) {
                Button(
                    onClick = onNext,
                    modifier = Modifier.padding(top = 16.dp).fillMaxWidth().heightIn(min = Sizes.buttonHeight),
                ) {
                    Text(stringResource(R.string.next_level))
                }
            }
            TextButton(
                onClick = onLevels,
                modifier = Modifier.fillMaxWidth().heightIn(min = Sizes.touchTargetMin),
            ) {
                Text(stringResource(R.string.back_to_levels))
            }
        }
    }
}
