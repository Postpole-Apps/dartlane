package com.postpole.dartlane.ui.settings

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.postpole.dartlane.R
import com.postpole.dartlane.ui.theme.BoardTheme
import com.postpole.dartlane.ui.theme.boardColors

/** The name of a board theme, as shown under its swatch. */
fun BoardTheme.labelRes(): Int = when (this) {
    BoardTheme.SLATE -> R.string.theme_slate
    BoardTheme.SAND -> R.string.theme_sand
    BoardTheme.MOSS -> R.string.theme_moss
    BoardTheme.INK -> R.string.theme_ink
    BoardTheme.DUSK -> R.string.theme_dusk
}

/**
 * Settings → Game → "Board colours": a row of five 48 dp round swatches (the dart colour on the board
 * colour) with the theme names under them. Pro themes carry a 16 dp lock while [isPro] is false;
 * tapping one still calls [onSelect], and the caller opens the Pro screen.
 */
@Composable
fun BoardThemePicker(selected: BoardTheme, isPro: Boolean, onSelect: (BoardTheme) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(stringResource(R.string.settings_board_theme), style = MaterialTheme.typography.bodyLarge)
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BoardTheme.entries.forEach { theme ->
                Swatch(theme, selected = theme == selected, locked = theme.isPro && !isPro, onClick = { onSelect(theme) })
            }
        }
    }
}

@Composable
private fun Swatch(theme: BoardTheme, selected: Boolean, locked: Boolean, onClick: () -> Unit) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val colors = theme.boardColors(dark)
    val name = stringResource(theme.labelRes())
    val description = when {
        locked -> stringResource(R.string.cd_theme_swatch_locked, name)
        selected -> stringResource(R.string.cd_theme_swatch_selected, name)
        else -> stringResource(R.string.cd_theme_swatch, name)
    }
    Column(
        Modifier
            .width(64.dp)
            .heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(colors.boardBackground)
                .border(
                    width = if (selected) 3.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(width = 24.dp, height = 10.dp).clip(RoundedCornerShape(5.dp)).background(colors.dart))
            if (locked) {
                Icon(
                    Icons.Filled.Lock,
                    contentDescription = null,
                    tint = colors.dart,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp).size(16.dp),
                )
            }
        }
        Text(
            name,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp).clearAndSetSemantics { },
        )
    }
}
