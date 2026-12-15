package com.postpole.dartlane.ui.levels

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.postpole.dartlane.R
import com.postpole.dartlane.engine.LevelCatalog
import com.postpole.dartlane.ui.theme.Sizes

/** One row of the chapter sheet: a chapter the player has reached and how much of it is cleared. */
data class ChapterRow(val chapter: Int, val cleared: Int, val total: Int)

/** Chapters `1..chapterOf(currentLevel)` only; a chapter beyond the current one is locked and never listed. */
fun chapterRows(currentLevel: Int, cleared: Set<Int>): List<ChapterRow> =
    (1..LevelCatalog.chapterOf(currentLevel)).map { chapter ->
        val range = LevelCatalog.levelsIn(chapter)
        ChapterRow(chapter, range.count { it in cleared }, range.count())
    }

/**
 * Grid index of a chapter's header: [leadingItems] (Continue card, plus the Expert card if shown)
 * then a header and the tiles of every earlier chapter.
 */
fun gridIndexOfChapter(chapter: Int, leadingItems: Int = 1): Int {
    var index = leadingItems
    for (earlier in 1 until chapter) index += 1 + LevelCatalog.levelsIn(earlier).count()
    return index
}

/** Bottom sheet of reachable chapters, with a "Current level" row first. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChapterSheet(
    rows: List<ChapterRow>,
    onCurrentLevel: () -> Unit,
    onChapter: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            stringResource(R.string.chapters_sheet_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { heading() },
        )
        LazyColumn {
            item(key = "current") {
                SheetRow(stringResource(R.string.chapters_current_level), null, onCurrentLevel)
            }
            items(rows, key = { "chapter-${it.chapter}" }) { row ->
                SheetRow(
                    stringResource(R.string.chapter_format, row.chapter),
                    pluralStringResource(R.plurals.chapter_cleared, row.cleared, row.cleared, row.total),
                ) { onChapter(row.chapter) }
            }
        }
    }
}

@Composable
private fun SheetRow(title: String, detail: String?, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Sizes.touchTargetMin)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        if (detail != null) {
            Text(detail, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
