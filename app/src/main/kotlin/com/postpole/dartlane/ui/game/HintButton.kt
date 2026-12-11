package com.postpole.dartlane.ui.game

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.postpole.dartlane.R
import com.postpole.dartlane.ui.theme.NumberStyles
import com.postpole.dartlane.ui.theme.Sizes

/**
 * The Hint button. [hintsLeft] is today's free hints, or null on the levels where hints are
 * unlimited (no badge then). It stays enabled at 0: tapping it opens the "no hints left" sheet.
 */
@Composable
fun HintButton(hintsLeft: Int?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val description = if (hintsLeft != null) {
        pluralStringResource(R.plurals.cd_hint_left, hintsLeft, hintsLeft)
    } else {
        stringResource(R.string.cd_hint_unlimited)
    }
    BadgedBox(
        badge = {
            if (hintsLeft != null) {
                Badge {
                    Text(
                        hintsLeft.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFeatureSettings = NumberStyles.counter.fontFeatureSettings,
                        ),
                        maxLines = 1,
                    )
                }
            }
        },
        // Keeps the badge inside the button bounds, even at a large font scale.
        modifier = modifier.padding(end = 4.dp),
    ) {
        FilledTonalButton(
            onClick = onClick,
            modifier = Modifier
                .heightIn(min = Sizes.touchTargetMin)
                .semantics { contentDescription = description },
        ) {
            Icon(painterResource(R.drawable.ic_hint), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.hint), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
