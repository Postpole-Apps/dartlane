package com.postpole.dartlane.ui.game

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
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

/** The Hint button. [hintsLeft] is null on levels 1-3, where hints are unlimited and there is no badge. */
@Composable
fun HintButton(hintsLeft: Int?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val description = if (hintsLeft != null) {
        pluralStringResource(R.plurals.cd_hint_left, hintsLeft, hintsLeft)
    } else {
        stringResource(R.string.hint)
    }
    BadgedBox(
        badge = {
            if (hintsLeft != null) {
                // Pulled inside the button so it stays within bounds at large font scales.
                Badge(Modifier.offset(x = (-6).dp, y = 6.dp)) {
                    Text(
                        hintsLeft.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFeatureSettings = NumberStyles.counter.fontFeatureSettings,
                        ),
                    )
                }
            }
        },
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        FilledTonalButton(onClick = onClick, modifier = Modifier.heightIn(min = Sizes.touchTargetMin)) {
            Icon(painterResource(R.drawable.ic_hint), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.hint), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
