package com.postpole.dartlane.ui.levels

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.semantics.heading
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.postpole.dartlane.R
import com.postpole.dartlane.ads.LevelsBannerSlot
import com.postpole.dartlane.ads.PromptSurface
import com.postpole.dartlane.ui.pro.ProPromptCard
import com.postpole.dartlane.ui.pro.ProPromptViewModel
import com.postpole.dartlane.engine.LevelCatalog
import com.postpole.dartlane.engine.Track
import com.postpole.dartlane.ui.theme.NumberStyles
import com.postpole.dartlane.ui.theme.Sizes
import kotlinx.coroutines.flow.first

/** Trigger logged when a free user taps the Expert card (a hard gate to the Pro screen). */
const val TRIGGER_EXPERT_LOCKED = "expert_locked"

/** The main Levels screen. A free user tapping the Expert card gets [onOpenPro] (`expert_locked`). */
@Composable
fun LevelsScreen(
    onOpenSettings: () -> Unit,
    onOpenLevel: (Int) -> Unit,
    onOpenExpert: () -> Unit,
    onOpenPro: (String) -> Unit,
    viewModel: LevelsViewModel = hiltViewModel(),
    promptViewModel: ProPromptViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val bannerAllowed by viewModel.bannerAllowed.collectAsStateWithLifecycle()
    val isPro by viewModel.isPro.collectAsStateWithLifecycle()
    val card by promptViewModel.card.collectAsStateWithLifecycle()
    val price by promptViewModel.price.collectAsStateWithLifecycle()
    // R2: the list has settled after a game was left. Nothing is evaluated when Levels is merely opened.
    val loaded = state?.loadFailed == false
    LaunchedEffect(loaded) { if (loaded) promptViewModel.onLevelsSettled() }
    DisposableEffect(promptViewModel) { onDispose { promptViewModel.onHidden(PromptSurface.CARD) } }
    LevelsContent(
        promptCard = card?.let { prompt ->
            {
                ProPromptCard(
                    trigger = prompt.trigger,
                    price = price,
                    onCta = { promptViewModel.onCta()?.let(onOpenPro) },
                    onDismiss = promptViewModel::onDismissed,
                )
            }
        },
        state = state,
        onOpenSettings = onOpenSettings,
        onOpenLevel = { level ->
            viewModel.onLevelSelected(level)
            onOpenLevel(level)
        },
        banner = { LevelsBannerSlot(allowed = bannerAllowed) },
        expertCard = if (isPro) ExpertCardState.Open else ExpertCardState.Locked,
        onExpertClick = { if (isPro) onOpenExpert() else onOpenPro(TRIGGER_EXPERT_LOCKED) },
        onRetry = viewModel::retry,
    )
}

/** The Expert track's Levels screen (`levels/expert`): the same UI, titled Expert, with no banner. */
@Composable
fun ExpertLevelsScreen(
    onBack: () -> Unit,
    onOpenLevel: (Int) -> Unit,
    viewModel: LevelsViewModel = hiltViewModel(),
) {
    val state by viewModel.expertState.collectAsStateWithLifecycle()
    LevelsContent(
        state = state,
        onOpenSettings = null,
        onOpenLevel = { level ->
            viewModel.onLevelSelected(level, Track.EXPERT)
            onOpenLevel(level)
        },
        title = R.string.expert_title,
        onBack = onBack,
        onRetry = viewModel::retry,
    )
}

/** How the Expert card on the main Levels screen looks and behaves. */
enum class ExpertCardState { Locked, Open }

private enum class TileState { Cleared, Current, Locked }

/** Content-description resource for a tile; cleared tiles with a clean best result say so. */
private fun tileDescriptionRes(tileState: TileState, clean: Boolean): Int = when (tileState) {
    TileState.Cleared -> if (clean) R.string.cd_level_cleared_clean else R.string.cd_level_cleared
    TileState.Current -> R.string.cd_level_current
    TileState.Locked -> R.string.cd_level_locked
}

/** Stateless Levels screen. A null [state] means progress is still loading. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LevelsContent(
    state: LevelsUiState?,
    onOpenSettings: (() -> Unit)?,
    onOpenLevel: (Int) -> Unit,
    /** The banner slot, in the bottom bar so the list ends exactly where the slot begins. */
    banner: @Composable () -> Unit = {},
    title: Int = R.string.levels_title,
    /** Shows a back arrow instead of the settings button (the Expert screen). */
    onBack: (() -> Unit)? = null,
    /** The Expert card under Continue; null hides it. */
    expertCard: ExpertCardState? = null,
    onExpertClick: () -> Unit = {},
    /** The inline Pro card, between the Continue card and the first chapter; null when none is due. */
    promptCard: (@Composable () -> Unit)? = null,
    /** Reads progress again; used by the retry shown when [LevelsUiState.loadFailed]. */
    onRetry: () -> Unit = {},
) {
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    var showChapters by remember { mutableStateOf(false) }
    val tilePx = with(LocalDensity.current) { Sizes.levelTile.roundToPx() }
    // Grid items before the first chapter header: the Continue card, the Pro card and the Expert card when shown.
    val leading = 1 + (if (promptCard != null) 1 else 0) + (if (expertCard != null) 1 else 0)
    // Opening scroll target (unchanged arithmetic: the Pro card is not counted here).
    val currentIndex = if (state == null) 0 else remember(state.currentLevel, expertCard) {
        val chapter = LevelCatalog.chapterOf(state.currentLevel)
        gridIndexOfChapter(chapter, if (expertCard != null) 2 else 1) +
            1 + (state.currentLevel - LevelCatalog.levelsIn(chapter).first)
    }
    Scaffold(
        bottomBar = banner,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack, modifier = Modifier.size(Sizes.touchTargetMin)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    }
                },
                actions = {
                    if (state != null) {
                        TextButton(onClick = { showChapters = true }, modifier = Modifier.heightIn(min = Sizes.touchTargetMin)) {
                            Text(stringResource(R.string.chapters_action))
                        }
                    }
                    if (onOpenSettings != null) {
                        IconButton(onClick = onOpenSettings, modifier = Modifier.size(Sizes.touchTargetMin)) {
                            Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.cd_settings))
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (state == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.levels_loading))
            }
        } else {
            Column(Modifier.fillMaxSize().padding(padding)) {
                if (state.loadFailed) LoadFailedRow(onRetry)
                LevelsGrid(state, onOpenLevel, expertCard, onExpertClick, promptCard, gridState, currentIndex, Modifier.weight(1f))
            }
        }
    }
    if (showChapters && state != null) {
        ChaptersSheet(
            rows = chapterRows(state.currentLevel, state.cleared),
            onDismiss = { showChapters = false },
            onCurrent = {
                showChapters = false
                scope.launch { gridState.scrollToCurrent(currentIndex, tilePx) }
            },
            onChapter = { chapter ->
                showChapters = false
                scope.launch { gridState.scrollToItem(gridIndexOfChapter(chapter, leading)) }
            },
        )
    }
}

/** Shown above the fallback list (level 1, nothing cleared) when stored progress could not be read. */
@Composable
private fun LoadFailedRow(onRetry: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Sizes.screenMargin),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.levels_load_failed),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = Sizes.touchTargetMin)) {
            Text(stringResource(R.string.levels_retry))
        }
    }
}

/** One row of the chapter sheet: a chapter and how many of its levels are cleared. */
data class ChapterRow(val chapter: Int, val cleared: Int, val total: Int)

/** Rows for chapters `1..chapterOf(currentLevel)`; locked chapters are never listed. */
fun chapterRows(currentLevel: Int, cleared: Set<Int>): List<ChapterRow> =
    (1..LevelCatalog.chapterOf(currentLevel)).map { chapter ->
        val range = LevelCatalog.levelsIn(chapter)
        ChapterRow(chapter, range.count { it in cleared }, range.count())
    }

/**
 * Grid index of a chapter's header: [leadingItems] (the Continue card, plus the Expert and Pro cards when shown)
 * then a header and the tiles for every earlier chapter.
 */
fun gridIndexOfChapter(chapter: Int, leadingItems: Int = 1): Int {
    var index = leadingItems
    for (earlier in 1 until chapter) index += 1 + LevelCatalog.levelsIn(earlier).count()
    return index
}

private suspend fun LazyGridState.scrollToCurrent(currentIndex: Int, tilePx: Int) {
    val viewport = snapshotFlow { layoutInfo.viewportSize.height }.first { it > 0 }
    scrollToItem(currentIndex, -((viewport - tilePx) / 2).coerceAtLeast(0))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChaptersSheet(
    rows: List<ChapterRow>,
    onDismiss: () -> Unit,
    onCurrent: () -> Unit,
    onChapter: (Int) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            stringResource(R.string.chapters_sheet_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp).semantics { heading() },
        )
        LazyColumn {
            item(key = "current") {
                SheetRow(onClick = onCurrent) {
                    Text(stringResource(R.string.chapters_current_level), style = MaterialTheme.typography.titleSmall)
                }
            }
            items(rows, key = { it.chapter }) { row ->
                SheetRow(onClick = { onChapter(row.chapter) }) {
                    Text(
                        stringResource(R.string.chapter_format, row.chapter),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        pluralStringResource(R.plurals.chapter_cleared, row.cleared, row.cleared, row.total),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SheetRow(onClick: () -> Unit, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Sizes.touchTargetMin).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun LevelsGrid(
    state: LevelsUiState,
    onOpenLevel: (Int) -> Unit,
    expertCard: ExpertCardState?,
    onExpertClick: () -> Unit,
    promptCard: (@Composable () -> Unit)?,
    gridState: LazyGridState,
    currentIndex: Int,
    modifier: Modifier,
) {
    val lastChapter = LevelCatalog.chapterOf(state.currentLevel)
    val tilePx = with(LocalDensity.current) { Sizes.levelTile.roundToPx() }
    LaunchedEffect(Unit) { gridState.scrollToCurrent(currentIndex, tilePx) }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(Sizes.levelTile),
        state = gridState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(Sizes.screenMargin),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "continue", span = { GridItemSpan(maxLineSpan) }) {
            ContinueCard(state, onOpenLevel)
        }
        if (promptCard != null) {
            item(key = "pro-prompt", span = { GridItemSpan(maxLineSpan) }) { promptCard() }
        }
        if (expertCard != null) {
            item(key = "expert", span = { GridItemSpan(maxLineSpan) }) {
                ExpertCard(locked = expertCard == ExpertCardState.Locked, onClick = onExpertClick)
            }
        }
        for (chapter in 1..lastChapter) {
            val range = LevelCatalog.levelsIn(chapter)
            item(key = "chapter-$chapter", span = { GridItemSpan(maxLineSpan) }) {
                ChapterHeader(chapter, range.count { it in state.cleared }, range.count(), range.count { it in state.clean })
            }
            items(range.count(), key = { "level-${range.first + it}" }) { offset ->
                val level = range.first + offset
                val tileState = when {
                    level > state.currentLevel -> TileState.Locked
                    level in state.cleared -> TileState.Cleared
                    else -> TileState.Current
                }
                LevelTile(level, tileState, tileState == TileState.Cleared && level in state.clean, onOpenLevel)
            }
        }
    }
}

@Composable
private fun ContinueCard(state: LevelsUiState, onOpenLevel: (Int) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(16.dp),
    ) {
        Text(stringResource(R.string.continue_title), style = MaterialTheme.typography.titleMedium)
        val line = stringResource(R.string.continue_level_format, state.currentLevel) +
            if (state.savedGameLevel == state.currentLevel) stringResource(R.string.continue_in_progress) else ""
        Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(
            onClick = { onOpenLevel(state.currentLevel) },
            modifier = Modifier.padding(top = 12.dp).fillMaxWidth().height(Sizes.buttonHeight),
        ) {
            Text(stringResource(R.string.continue_play))
        }
    }
}

/** Opens the Expert track, or the Pro screen while it is locked (then a 24 dp lock shows at the end). */
@Composable
private fun ExpertCard(locked: Boolean, onClick: () -> Unit) {
    OutlinedCard(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = Sizes.touchTargetMin),
    ) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.expert_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.expert_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (locked) {
                Icon(
                    Icons.Filled.Lock,
                    contentDescription = stringResource(R.string.cd_expert_locked),
                    modifier = Modifier.padding(start = 12.dp).size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun ChapterHeader(chapter: Int, cleared: Int, total: Int, clean: Int) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Sizes.touchTargetMin),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            stringResource(R.string.chapter_format, chapter),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f),
        )
        Text(
            stringResource(
                R.string.chapter_progress_format,
                pluralStringResource(R.plurals.chapter_cleared, cleared, cleared, total),
                pluralStringResource(R.plurals.chapter_clean, clean, clean),
            ),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
private fun LevelTile(level: Int, tileState: TileState, clean: Boolean, onOpenLevel: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val (container, content) = when (tileState) {
        TileState.Cleared -> colors.primaryContainer to colors.onPrimaryContainer
        TileState.Current -> colors.primary to colors.onPrimary
        TileState.Locked -> colors.surfaceContainerHigh to colors.onSurfaceVariant
    }
    val description = stringResource(tileDescriptionRes(tileState, clean), level)
    val ring = colors.tertiary
    var base = Modifier.size(Sizes.levelTile)
    if (tileState == TileState.Current) base = base.then(Modifier.ringBehind(ring, 2.dp, 16.dp))
    base = base.clip(shape).background(container)
    if (tileState != TileState.Locked) base = base.clickable(role = Role.Button) { onOpenLevel(level) }
    Box(base.semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
            TileNumber(level, content)
            when (tileState) {
                TileState.Cleared -> {
                    TileIcon(Icons.Filled.Check, content)
                    if (clean) {
                        Icon(
                            Icons.Filled.Star,
                            contentDescription = null,
                            tint = colors.tertiary,
                            modifier = Modifier.align(Alignment.BottomStart).padding(4.dp).size(16.dp),
                        )
                    }
                }
                TileState.Locked -> TileIcon(Icons.Filled.Lock, content)
                TileState.Current -> Unit
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.TileIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color) {
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp).size(16.dp))
}

/** Tabular figures; the size steps down until the number fits the tile (large font scales). */
@Composable
private fun TileNumber(level: Int, color: Color) {
    val base: TextStyle = MaterialTheme.typography.titleMedium.copy(
        fontFeatureSettings = NumberStyles.counter.fontFeatureSettings,
    )
    var size by remember(level) { mutableStateOf(base.fontSize) }
    Text(
        text = level.toString(),
        style = base.copy(fontSize = size),
        color = color,
        maxLines = 1,
        softWrap = false,
        onTextLayout = { if (it.didOverflowWidth && size.value > 8f) size = (size.value * 0.9f).sp },
    )
}

private fun Modifier.ringBehind(color: Color, width: androidx.compose.ui.unit.Dp, radius: androidx.compose.ui.unit.Dp): Modifier =
    drawBehind {
        val w = width.toPx()
        // The stroke is centred on its path, so inset the path by half a width to sit fully outside.
        drawRoundRect(
            color = color,
            topLeft = Offset(-w / 2, -w / 2),
            size = Size(size.width + w, size.height + w),
            cornerRadius = CornerRadius(radius.toPx() + w / 2),
            style = Stroke(w),
        )
    }
