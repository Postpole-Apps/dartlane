package com.postpole.dartlane.ui.pro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.postpole.dartlane.R
import com.postpole.dartlane.ads.DismissMethod
import com.postpole.dartlane.ads.PromptTrigger
import com.postpole.dartlane.ui.theme.LocalBoardColors
import com.postpole.dartlane.ui.theme.Sizes

/**
 * The inline Pro card in the Levels list. It is part of the list flow (never an overlay) and has no
 * lock icon. Text has no line cap, so it grows with the font size.
 */
@Composable
fun ProPromptCard(
    trigger: PromptTrigger,
    price: String?,
    onCta: () -> Unit,
    onDismiss: (DismissMethod) -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = when (trigger) {
        PromptTrigger.CHAPTER_COMPLETE -> stringResource(R.string.pro_card_chapter_title)
        PromptTrigger.CLEARS_MILESTONE -> stringResource(R.string.pro_card_clears_title, stringResource(R.string.app_name))
    }
    val body = when (trigger) {
        PromptTrigger.CHAPTER_COMPLETE -> stringResource(R.string.pro_card_chapter_body)
        PromptTrigger.CLEARS_MILESTONE -> stringResource(R.string.pro_card_clears_body)
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MiniBoard()
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f).padding(top = 12.dp),
                    )
                    CloseButton { onDismiss(DismissMethod.CLOSE) }
                }
                Text(
                    body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(onClick = onCta, modifier = Modifier.heightIn(min = Sizes.touchTargetMin)) {
                        Text(proCtaText(price))
                    }
                    TextButton(
                        onClick = { onDismiss(DismissMethod.NOT_NOW) },
                        modifier = Modifier.heightIn(min = Sizes.touchTargetMin),
                    ) {
                        Text(stringResource(R.string.pro_prompt_not_now))
                    }
                }
            }
        }
    }
}

/** A 64 dp static board: three darts (bars with a pointed head) in the current board theme. Decorative. */
@Composable
private fun MiniBoard() {
    val colors = LocalBoardColors.current
    Canvas(Modifier.size(64.dp).clearAndSetSemantics { }) {
        drawRoundRect(colors.boardBackground, size = size, cornerRadius = CornerRadius(12.dp.toPx()))
        val pad = 8.dp.toPx()
        val rowH = (size.height - pad * 2) / 3f
        val bar = rowH * 0.5f
        // Three rows of different lengths, all pointing right.
        val lengths = listOf(0.8f, 0.55f, 0.7f)
        lengths.forEachIndexed { row, fraction ->
            val width = (size.width - pad * 2) * fraction
            val top = pad + rowH * row + (rowH - bar) / 2f
            val head = bar * 0.9f
            val bodyEnd = width - head
            drawRoundRect(
                colors.dart,
                topLeft = Offset(pad, top),
                size = Size(bodyEnd, bar),
                cornerRadius = CornerRadius(bar / 2f),
            )
            val tip = Path().apply {
                moveTo(pad + bodyEnd - 1f, top)
                lineTo(pad + width, top + bar / 2f)
                lineTo(pad + bodyEnd - 1f, top + bar)
                close()
            }
            drawPath(tip, colors.dart)
        }
    }
}
