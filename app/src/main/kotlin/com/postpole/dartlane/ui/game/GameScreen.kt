package com.postpole.dartlane.ui.game

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.postpole.dartlane.R
import com.postpole.dartlane.ads.ActivePrompt
import com.postpole.dartlane.ads.DismissMethod
import com.postpole.dartlane.ads.PromptSurface
import com.postpole.dartlane.ui.pro.ProPromptSheet
import com.postpole.dartlane.ui.pro.ProPromptViewModel
import com.postpole.dartlane.engine.Dart
import com.postpole.dartlane.engine.Dir
import com.postpole.dartlane.review.launchInAppReview
import com.postpole.dartlane.ui.theme.LocalBoardColors
import com.postpole.dartlane.ui.theme.NumberStyles
import com.postpole.dartlane.ui.theme.Sizes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlin.math.floor

private val CardPadding = 12.dp
private val HitSlack = 4.dp

/** [level] is the plain level number. [onNext] opens the next level in place of this one. */
@Composable
fun GameScreen(
    level: Int,
    onBack: () -> Unit,
    onNext: (Int) -> Unit,
    onOpenPro: (String) -> Unit = {},
    viewModel: GameViewModel = hiltViewModel(),
    promptViewModel: ProPromptViewModel = hiltViewModel(),
) {
    val sheet by promptViewModel.sheet.collectAsStateWithLifecycle()
    val promptPrice by promptViewModel.price.collectAsStateWithLifecycle()
    DisposableEffect(promptViewModel) { onDispose { promptViewModel.onHidden(PromptSurface.SHEET) } }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val hapticsEnabled by viewModel.hapticsEnabled.collectAsStateWithLifecycle()
    val loadFailed by viewModel.loadFailed.collectAsStateWithLifecycle()
    val rewardedAvailable by viewModel.rewardedAvailable.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hooks = viewModel.hooks

    val reduced = remember(context) { isReducedMotion(context) }
    SideEffect { viewModel.reducedMotion = reduced }
    val soundEnabled by viewModel.soundEnabled.collectAsStateWithLifecycle()
    val sounds = remember(context) {
        SoundSession(create = { AndroidSoundPlayer(context.applicationContext) }, ringerSilent = { isRingerSilent(context) })
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { sounds.start() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        sounds.stop()
        viewModel.onStop()
    }
    DisposableEffect(viewModel, sounds) {
        sounds.start()
        onDispose {
            sounds.stop()
            viewModel.onStop()
        }
    }

    val leave: () -> Unit = {
        viewModel.onStop()
        onBack()
    }
    BackHandler(onBack = leave)

    val current = state
    LaunchedEffect(current?.reviewRequested) {
        if (current?.reviewRequested == true) {
            context.findActivity()?.let { launchInAppReview(it, viewModel::onReviewError) }
            viewModel.onReviewHandled()
        }
    }

    GameContent(
        level = level,
        state = current,
        effects = viewModel.effects,
        reducedMotion = reduced,
        onBack = leave,
        onTap = viewModel::onTap,
        onUndo = viewModel::onUndo,
        onRestart = viewModel::onRestart,
        hapticsEnabled = hapticsEnabled,
        soundEnabled = soundEnabled,
        sounds = sounds,
        loadFailed = loadFailed,
        onHint = viewModel::onHint,
        onHintsOutDismiss = viewModel::onHintsOutDismissed,
        onReplay = viewModel::onReplay,
        rewardedAvailable = rewardedAvailable,
        onWatchRewarded = { context.findActivity()?.let(viewModel::onWatchRewardedHint) },
        onNext = {
            scope.launch {
                context.findActivity()?.let { hooks.beforeLeavingCleared(it, level) }
                // The Pro button on the sheet opens Pro; the player stays on the cleared card.
                if (!promptViewModel.consumeCta()) onNext(level + 1)
            }
        },
        onLevels = {
            scope.launch {
                context.findActivity()?.let { hooks.beforeLeavingCleared(it, level) }
                if (!promptViewModel.consumeCta()) onBack()
            }
        },
        promptSheet = {
            ProPromptSheetHost(
                prompt = sheet,
                threshold = promptViewModel.threshold,
                price = promptPrice,
                onCta = { promptViewModel.onCta()?.let(onOpenPro) },
                onDismiss = promptViewModel::onDismissed,
            )
        },
    )
}

/** Draws the automatic Pro sheet over the cleared card while a sheet prompt is active; nothing otherwise. */
@Composable
fun ProPromptSheetHost(
    prompt: ActivePrompt?,
    threshold: Int,
    price: String?,
    onCta: () -> Unit,
    onDismiss: (DismissMethod) -> Unit,
) {
    if (prompt?.surface == PromptSurface.SHEET) {
        ProPromptSheet(threshold = threshold, price = price, onCta = onCta, onDismiss = onDismiss)
    }
}

/** Stateless game screen. A null [state] means the board is still loading. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameContent(
    level: Int,
    state: GameUiState?,
    effects: Flow<GameEffect>,
    reducedMotion: Boolean,
    onBack: () -> Unit,
    onTap: (Int) -> Unit,
    onUndo: () -> Unit,
    onRestart: () -> Unit,
    onNext: () -> Unit,
    onLevels: () -> Unit,
    hapticsEnabled: Boolean = true,
    soundEnabled: Boolean = true,
    sounds: SoundSession? = null,
    loadFailed: Boolean = false,
    onHint: () -> Unit = {},
    onHintsOutDismiss: () -> Unit = {},
    onReplay: () -> Unit = {},
    rewardedAvailable: Boolean = false,
    onWatchRewarded: () -> Unit = {},
    /** The automatic Pro sheet, drawn over the cleared card only (it is never shown mid-board). */
    promptSheet: @Composable () -> Unit = {},
) {
    var confirmRestart by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(R.string.game_title_format, level), maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
        bottomBar = {
            if (state != null) {
                if (state.cleared) {
                    ClearedCard(
                        level = state.level,
                        taps = state.taps,
                        bumps = state.bumps,
                        hasNext = state.hasNext,
                        onNext = onNext,
                        onLevels = onLevels,
                        onReplay = onReplay,
                    )
                } else {
                    ControlBar(
                        canUndo = state.canUndo,
                        canRestart = state.canRestart,
                        hintsLeft = state.hintsLeft,
                        onHint = onHint,
                        onUndo = onUndo,
                        onRestart = {
                            if (state.taps <= GameViewModel.RESTART_CONFIRM_ABOVE_TAPS) onRestart() else confirmRestart = true
                        },
                    )
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state != null) {
                StatusRow(state)
                if (state.showTip) IntroTip(state.level)
                BoardArea(state, effects, reducedMotion, hapticsEnabled, soundEnabled, sounds, onTap, Modifier.weight(1f))
            } else if (loadFailed) {
                Column(
                    Modifier.fillMaxSize().padding(Sizes.screenMargin),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        stringResource(R.string.game_load_error),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    Spacer(Modifier.height(16.dp))
                    FilledTonalButton(onClick = onBack, modifier = Modifier.heightIn(min = Sizes.touchTargetMin)) {
                        Text(stringResource(R.string.game_load_error_back))
                    }
                }
            }
        }
    }
    if (state?.hintsOutOpen == true) {
        HintsOutSheet(
            onDismiss = onHintsOutDismiss,
            rewardedAvailable = rewardedAvailable,
            onWatchRewarded = onWatchRewarded,
        )
    }
    promptSheet()
    if (confirmRestart) {
        AlertDialog(
            onDismissRequest = { confirmRestart = false },
            title = { Text(stringResource(R.string.restart_title)) },
            text = { Text(stringResource(R.string.restart_message)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestart = false
                    onRestart()
                }) { Text(stringResource(R.string.restart)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRestart = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun StatusRow(state: GameUiState) {
    val left = pluralStringResource(R.plurals.darts_left, state.remaining.size, state.remaining.size)
    val bumps = pluralStringResource(R.plurals.bumps_count, state.bumps, state.bumps)
    val tapAnnouncement = when (state.lastResult) {
        TapResult.None -> null
        TapResult.Cleared -> stringResource(R.string.a11y_exit)
        TapResult.Blocked -> stringResource(R.string.a11y_bump)
    }
    val hinted = state.hintDartId?.let { id -> state.board.darts.firstOrNull { it.id == id } }
    val hintAnnouncement = hinted?.let { dart ->
        stringResource(
            R.string.a11y_hint_format,
            stringResource(dart.dir.label()),
            dart.cells.minOf { it.y } + 1,
            dart.cells.minOf { it.x } + 1,
        )
    }
    // A repeated hint has the same words; the zero-width space (flipped each time) makes the live
    // region change so TalkBack says it again.
    val repeatMark = if (hinted != null && state.hintTick % 2 == 0) "​" else ""
    val description = (listOfNotNull(hintAnnouncement ?: tapAnnouncement, left, bumps).joinToString(". ")) + repeatMark
    val style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = NumberStyles.counter.fontFeatureSettings)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .padding(horizontal = Sizes.screenMargin)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                liveRegion = LiveRegionMode.Polite
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            left,
            style = style,
            modifier = Modifier.weight(1f),
        )
        Text(
            bumps,
            style = style,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
private fun BoardArea(
    state: GameUiState,
    effects: Flow<GameEffect>,
    reducedMotion: Boolean,
    hapticsEnabled: Boolean,
    soundEnabled: Boolean,
    sounds: SoundSession?,
    onTap: (Int) -> Unit,
    modifier: Modifier,
) {
    val board = state.board
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val availW = minOf(maxWidth - Sizes.screenMargin * 2, Sizes.boardMaxWidth) - CardPadding * 2
        val availH = maxHeight - CardPadding * 2
        val size = cellSize(availW, availH, board.width, board.height)
        val cellPx = floor(with(density) { size.cell.toPx() }).toInt()
        val gridW = with(density) { (cellPx * board.width).toDp() }
        val gridH = with(density) { (cellPx * board.height).toDp() }
        val scrollModifier = if (size.needsScroll) Modifier.verticalScroll(rememberScrollState()) else Modifier
        Box(Modifier.fillMaxSize().then(scrollModifier), contentAlignment = Alignment.Center) {
            Board(state, cellPx, gridW, gridH, effects, reducedMotion, hapticsEnabled, soundEnabled, sounds, onTap)
        }
    }
}

@Composable
private fun Board(
    state: GameUiState,
    cellPx: Int,
    gridW: androidx.compose.ui.unit.Dp,
    gridH: androidx.compose.ui.unit.Dp,
    effects: Flow<GameEffect>,
    reducedMotion: Boolean,
    hapticsEnabled: Boolean,
    soundEnabled: Boolean,
    sounds: SoundSession?,
    onTap: (Int) -> Unit,
) {
    val board = state.board
    val colors = LocalBoardColors.current
    val density = LocalDensity.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val animator = remember(board, reducedMotion) { BoardAnimator(scope, reducedMotion) }
    val shakePx = with(density) { 2.dp.toPx() }
    val currentRemaining by rememberUpdatedState(state.remaining)
    val currentOnTap by rememberUpdatedState(onTap)
    val currentHaptics by rememberUpdatedState(hapticsEnabled)
    val currentSound by rememberUpdatedState(soundEnabled)
    val seam = remember(view) {
        object : HapticSeam {
            override fun exit() = view.performExitHaptic()
            override fun bump() = view.performBumpHaptic()
        }
    }

    LaunchedEffect(effects, animator) {
        effects.collect { effect ->
            when (effect) {
                is GameEffect.Exit -> animator.exit(effect.dartId, effect.travel)
                is GameEffect.Bump -> {
                    val dart = board.darts.first { it.id == effect.dartId }
                    animator.bump(effect.dartId, effect.blockerId, effect.gap, dart.dir, shakePx)
                }
                is GameEffect.Restore -> animator.restore(effect.dartId)
            }
            performHaptic(effect, currentHaptics, seam)
            sounds?.onEffect(effect, currentSound)
        }
    }

    val padPx = with(density) { CardPadding.toPx() }
    val slackPx = with(density) { HitSlack.toPx() }
    Box(
        Modifier
            .size(gridW + CardPadding * 2, gridH + CardPadding * 2)
            .clip(RoundedCornerShape(20.dp))
            .background(colors.boardBackground)
            .pointerInput(board, cellPx) {
                detectTapGestures { tap ->
                    val id = resolveTap(
                        board, cellPx.toFloat(), Offset(tap.x - padPx, tap.y - padPx), slackPx, currentRemaining,
                    )
                    if (id != null) currentOnTap(id)
                }
            },
    ) {
        Box(Modifier.padding(CardPadding).size(gridW, gridH)) {
            BoardCanvas(
                board, state.remaining, cellPx, colors, animator,
                hintDartId = state.hintDartId,
                hintTick = state.hintTick,
                hintOutline = MaterialTheme.colorScheme.tertiary,
                reducedMotion = reducedMotion,
            )
            // Semantics only: touches are resolved by the single pointerInput above.
            for (dart in board.darts) {
                if (dart.id in state.remaining) DartSemantics(dart, cellPx, onTap)
            }
        }
    }
}

@Composable
private fun DartSemantics(dart: Dart, cellPx: Int, onTap: (Int) -> Unit) {
    val density = LocalDensity.current
    val slack = with(density) { HitSlack.roundToPx() }
    val left = dart.cells.minOf { it.x } * cellPx - slack
    val top = dart.cells.minOf { it.y } * cellPx - slack
    val width = (dart.cells.maxOf { it.x } + 1) * cellPx + slack - left
    val height = (dart.cells.maxOf { it.y } + 1) * cellPx + slack - top
    val direction = stringResource(dart.dir.label())
    // Row and column are 1-based and name the dart's top-left cell.
    val description = stringResource(
        R.string.cd_dart_format,
        direction,
        dart.length,
        dart.cells.minOf { it.y } + 1,
        dart.cells.minOf { it.x } + 1,
    )
    val action = stringResource(R.string.cd_dart_action)
    Box(
        Modifier
            .offset { IntOffset(left, top) }
            .size(with(density) { width.toDp() }, with(density) { height.toDp() })
            .semantics {
                contentDescription = description
                role = Role.Button
                onClick(label = action) {
                    onTap(dart.id)
                    true
                }
            },
    )
}

private fun Dir.label(): Int = when (this) {
    Dir.UP -> R.string.dir_up
    Dir.DOWN -> R.string.dir_down
    Dir.LEFT -> R.string.dir_left
    Dir.RIGHT -> R.string.dir_right
}

@Composable
private fun ControlBar(
    canUndo: Boolean,
    canRestart: Boolean,
    hintsLeft: Int?,
    onHint: () -> Unit,
    onUndo: () -> Unit,
    onRestart: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .navigationBarsPadding()
            .heightIn(min = 80.dp)
            .padding(horizontal = Sizes.screenMargin),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        FilledTonalButton(
            onClick = onUndo,
            enabled = canUndo,
            modifier = Modifier.heightIn(min = Sizes.touchTargetMin),
        ) {
            Icon(painterResource(R.drawable.ic_undo), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.undo), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        HintButton(hintsLeft = hintsLeft, onClick = onHint)
        FilledTonalButton(
            onClick = onRestart,
            enabled = canRestart,
            modifier = Modifier.heightIn(min = Sizes.touchTargetMin),
        ) {
            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.restart), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** True when the system animation scale is 0, i.e. the user turned animations off. */
fun isReducedMotion(context: Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

private fun View.performExitHaptic() {
    performHapticFeedback(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.KEYBOARD_TAP,
    )
}

private fun View.performBumpHaptic() {
    performHapticFeedback(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS,
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
