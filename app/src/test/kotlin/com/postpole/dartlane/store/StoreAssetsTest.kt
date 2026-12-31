package com.postpole.dartlane.store

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.postpole.dartlane.R
import com.postpole.dartlane.data.LevelResult
import com.postpole.dartlane.engine.Board
import com.postpole.dartlane.engine.LevelGenerator
import com.postpole.dartlane.engine.lane
import com.postpole.dartlane.ui.game.BoardAnimator
import com.postpole.dartlane.ui.game.BoardCanvas
import com.postpole.dartlane.ui.game.GameContent
import com.postpole.dartlane.ui.game.GameUiState
import com.postpole.dartlane.ui.game.TapResult
import com.postpole.dartlane.ui.levels.LevelsContent
import com.postpole.dartlane.ui.levels.LevelsUiState
import com.postpole.dartlane.ui.stats.StatsContent
import com.postpole.dartlane.ui.stats.StatsUiState
import com.postpole.dartlane.ui.stats.TrackStats
import com.postpole.dartlane.ui.theme.DartlaneTheme
import com.postpole.dartlane.ui.theme.LocalBoardColors
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Regenerates the Play Store images in docs/store from the app's real composables, launcher
 * icon layers and theme. It only writes files when asked:
 *
 *     ./gradlew testDebugUnitTest --tests "*StoreAssetsTest" -PstoreAssets=true
 *
 * Without the property every test here is skipped. Demo data only: nothing is read from a device.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StoreAssetsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File? = System.getProperty("storeAssets.dir")?.let(::File)

    private fun save(relative: String) {
        val target = File(outDir, relative).also { it.parentFile.mkdirs() }
        rule.waitForIdle()
        // Draw the laid-out window straight into a bitmap (captureToImage times out under Robolectric).
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("STORE_ASSET $relative ${bitmap.width}x${bitmap.height}")
    }

    @Test
    @Config(qualifiers = "w512dp-h512dp-mdpi")
    fun icon512() {
        assumeTrue(outDir != null)
        rule.setContent { LauncherIcon(512.dp) }
        save("icon-512.png")
    }

    @Test
    @Config(qualifiers = "w1024dp-h500dp-mdpi")
    fun featureGraphic() {
        assumeTrue(outDir != null)
        val board = LevelGenerator().generate(18)
        rule.setContent {
            DartlaneTheme(darkTheme = true) {
                Row(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(horizontal = 64.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(48.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        LauncherIcon(120.dp, Modifier.clip(RoundedCornerShape(28.dp)))
                        Text(
                            stringName(),
                            fontSize = 64.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            "Tap a dart. Slide it out.",
                            fontSize = 28.sp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    FeatureBoard(board, Modifier.size(380.dp))
                }
            }
        }
        save("feature-graphic-1024x500.png")
    }

    // Phone shots below use w393dp-h786dp-xxhdpi = 1179 x 2358 px: 1:2, the tallest ratio Google Play accepts.

    @Test
    @Config(qualifiers = "w393dp-h786dp-xxhdpi")
    fun levels() {
        assumeTrue(outDir != null)
        val state = LevelsUiState(
            currentLevel = 14,
            cleared = (1..13).toSet(),
            savedGameLevel = null,
            clean = setOf(1, 2, 3, 5, 6, 8, 9, 12),
        )
        rule.setContent {
            DartlaneTheme(darkTheme = false) {
                LevelsContent(state = state, onOpenSettings = {}, onOpenLevel = {})
            }
        }
        rule.mainClock.advanceTimeBy(1_000)
        // The grid opens scrolled to the current level; show the top, with the Continue card.
        rule.onNode(hasScrollAction()).performScrollToIndex(0)
        rule.waitForIdle()
        save("screenshots/01-levels.png")
    }

    @Test
    @Config(qualifiers = "w393dp-h786dp-xxhdpi")
    fun gameStart() {
        assumeTrue(outDir != null)
        val board = LevelGenerator().generate(14)
        showGame(gameState(board, board.darts.map { it.id }.toSet(), taps = 0, bumps = 0))
        save("screenshots/02-board.png")
    }

    @Test
    @Config(qualifiers = "w393dp-h786dp-xxhdpi")
    fun gameMidPlay() {
        assumeTrue(outDir != null)
        val board = LevelGenerator().generate(14)
        val remaining = clearSome(board, steps = 5)
        showGame(gameState(board, remaining, taps = 6, bumps = 1, canUndo = true))
        save("screenshots/03-mid-play.png")
    }

    @Test
    @Config(qualifiers = "w393dp-h786dp-xxhdpi")
    fun levelCleared() {
        assumeTrue(outDir != null)
        val board = LevelGenerator().generate(14)
        showGame(gameState(board, emptySet(), taps = board.darts.size, bumps = 0, cleared = true))
        save("screenshots/04-level-cleared.png")
    }

    @Test
    @Config(qualifiers = "w393dp-h786dp-xxhdpi")
    fun stats() {
        assumeTrue(outDir != null)
        val state = StatsUiState.Content(
            main = TrackStats(cleared = 13, clean = 8, totalBumps = 9, firstClearAt = 1_767_225_600_000L),
            expert = null,
        )
        rule.setContent { DartlaneTheme(darkTheme = false) { StatsContent(state = state, onBack = {}) } }
        rule.waitForIdle()
        save("screenshots/05-stats.png")
    }

    private fun showGame(state: GameUiState) {
        rule.setContent {
            DartlaneTheme(darkTheme = false) {
                GameContent(
                    level = state.level,
                    state = state,
                    effects = emptyFlow(),
                    reducedMotion = true,
                    onBack = {},
                    onTap = {},
                    onUndo = {},
                    onRestart = {},
                    onNext = {},
                    onLevels = {},
                )
            }
        }
        rule.waitForIdle()
    }

    private fun gameState(
        board: Board,
        remaining: Set<Int>,
        taps: Int,
        bumps: Int,
        canUndo: Boolean = false,
        cleared: Boolean = false,
    ) = GameUiState(
        level = 14,
        board = board,
        remaining = remaining,
        taps = taps,
        bumps = bumps,
        canUndo = canUndo,
        canRestart = taps > 0 && !cleared,
        cleared = cleared,
        hasNext = true,
        lastResult = TapResult.None,
        reviewRequested = false,
        hintsLeft = if (cleared) null else 3,
    )

    /** Removes [steps] darts one at a time, each with a clear lane, so the state is a real position. */
    private fun clearSome(board: Board, steps: Int): Set<Int> {
        val remaining = board.darts.map { it.id }.toMutableSet()
        repeat(steps) {
            val free = board.darts.firstOrNull { d ->
                d.id in remaining && board.lane(d).none { cell -> board.occupant(cell)?.let { it in remaining } == true }
            } ?: return remaining
            remaining.remove(free.id)
        }
        return remaining
    }

    @Composable
    private fun stringName() = androidx.compose.ui.res.stringResource(R.string.app_name)

    /** The launcher icon: the real adaptive-icon layers, cropped to the 72 dp window a launcher shows. */
    @Composable
    private fun LauncherIcon(size: Dp, modifier: Modifier = Modifier) {
        // The 108 dp icon is drawn 1.5x larger than its box, so its centre 72 dp fills the box.
        Box(modifier.size(size).clipToBounds(), contentAlignment = Alignment.Center) {
            Box(Modifier.requiredSize(size * 1.5f)) {
                Image(painterResource(R.drawable.ic_launcher_background), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            }
        }
    }

    @Composable
    private fun FeatureBoard(board: Board, modifier: Modifier) {
        val scope = rememberCoroutineScope()
        val animator = androidx.compose.runtime.remember { BoardAnimator(scope, reducedMotion = true) }
        val colors = LocalBoardColors.current
        Box(
            modifier.clip(RoundedCornerShape(24.dp)).background(colors.boardBackground),
            contentAlignment = Alignment.Center,
        ) {
            val cell = 340 / maxOf(board.width, board.height)
            Box(Modifier.size((cell * board.width).dp, (cell * board.height).dp)) {
                BoardCanvas(board, board.darts.map { it.id }.toSet(), cell, colors, animator, reducedMotion = true)
            }
        }
    }
}
