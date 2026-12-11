package com.postpole.dartlane.ui.game

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.postpole.dartlane.R
import com.postpole.dartlane.ui.theme.Sizes

/** The tip text for [level], or null when that level has none. */
fun tipTextRes(level: Int): Int? = when (level) {
    1 -> R.string.tip_level1
    2 -> R.string.tip_level2
    else -> null
}

/** An inline card above the board (never over it) for levels 1 and 2. */
@Composable
fun IntroTip(level: Int, modifier: Modifier = Modifier) {
    val text = tipTextRes(level) ?: return
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier
            .padding(horizontal = Sizes.screenMargin, vertical = 4.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(12.dp),
    )
}
