package com.postpole.dartlane.ui

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.postpole.dartlane.R
import com.postpole.dartlane.ads.AdsHarness
import com.postpole.dartlane.ads.AdsLevelFlowHooks
import com.postpole.dartlane.ads.InterstitialController
import com.postpole.dartlane.ads.ProPromptConfig
import com.postpole.dartlane.ads.ProPromptCoordinator
import com.postpole.dartlane.ads.ProPromptPolicy
import com.postpole.dartlane.ads.ProPromptStore
import com.postpole.dartlane.analytics.AnalyticsEvents
import com.postpole.dartlane.engine.CHAIN
import com.postpole.dartlane.engine.board
import com.postpole.dartlane.ui.game.GameContent
import com.postpole.dartlane.ui.game.GameUiState
import com.postpole.dartlane.ui.game.ProPromptSheetHost
import com.postpole.dartlane.ui.game.TapResult
import com.postpole.dartlane.ui.theme.DartlaneTheme
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import java.time.Duration

/**
 * Every condition for the milestone sheet is met (session 3, install day 3, 30 clears, a free
 * player), and still nothing shows while the board is played. It shows only after the board is
 * cleared and Next level is tapped (rest point R1).
 */
@RunWith(RobolectricTestRunner::class)
class NoPromptMidBoardTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val tmp = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val activity: Activity = Robolectric.buildActivity(Activity::class.java).get()
    private var harness: AdsHarness? = null

    @After fun tearDown() {
        harness?.close()
    }

    private val chain = board(CHAIN)

    private fun state(cleared: Boolean, taps: Int) = GameUiState(
        level = 3,
        board = chain,
        remaining = if (cleared) emptySet() else setOf(1, 2, 3, 4),
        taps = taps,
        bumps = 0,
        canUndo = taps > 0 && !cleared,
        canRestart = taps > 0 && !cleared,
        cleared = cleared,
        hasNext = true,
        lastResult = TapResult.None,
        reviewRequested = false,
    )

    @Test fun nothingShowsMidBoard_onlyAfterTheBoardIsClearedAndNextIsTapped() {
        val h = AdsHarness(tmp.root).also { harness = it }
        h.consent.onActivityResumed(activity)
        runBlocking {
            h.sessions.onForeground()
            h.sessions.onBackground()
            h.clock.now = h.clock.now.plus(Duration.ofDays(3))
            h.sessions.onForeground()
            h.sessions.onBackground()
            h.clock.now = h.clock.now.plus(Duration.ofHours(1))
            h.sessions.onForeground()
        }
        h.ads.onForeground()
        val prompts = ProPromptCoordinator(
            store = ProPromptStore(h.dataStore),
            sessions = h.sessions,
            configSource = h.configSource,
            entitlements = h.entitlements,
            price = flowOf("PRICE"),
            policy = ProPromptPolicy(),
            clock = h.clock,
            analytics = h.analytics,
            scope = h.scope,
        )
        val hooks = AdsLevelFlowHooks(InterstitialController(h.sdk, h.ads, h.store, h.clock, h.analytics), prompts)
        runBlocking {
            prompts.onFirstClear(ProPromptConfig().clearsThreshold)
            prompts.onChapterComplete(1)
        }

        val title = context.resources.getQuantityString(R.plurals.pro_prompt_sheet_title, 30, 30)
        val cardTitle = context.getString(R.string.pro_card_chapter_title)
        var game by mutableStateOf(state(cleared = false, taps = 2))
        compose.setContent {
            val active by prompts.active.collectAsState()
            val scope = rememberCoroutineScope()
            DartlaneTheme(darkTheme = false) {
                GameContent(
                    level = 3,
                    state = game,
                    effects = emptyFlow(),
                    reducedMotion = true,
                    onBack = {},
                    onTap = {},
                    onUndo = {},
                    onRestart = {},
                    onNext = { scope.launch { hooks.beforeLeavingCleared(activity, 3) } },
                    onLevels = {},
                    promptSheet = {
                        ProPromptSheetHost(active, threshold = 30, price = "PRICE", onCta = {}, onDismiss = {})
                    },
                )
            }
        }

        // During play, and while idle: nothing, and the policy was never even asked.
        compose.waitForIdle()
        compose.onNodeWithText(title).assertDoesNotExist()
        compose.onNodeWithText(cardTitle).assertDoesNotExist()
        assertNull(prompts.active.value)
        assertTrue(h.analytics.events.none { it.first == AnalyticsEvents.PRO_PROMPT_SHOWN })
        assertEquals(false, h.sessions.proPromptShownThisSession)

        // The board is cleared: the cleared card shows, but the sheet does not yet.
        game = state(cleared = true, taps = 4)
        compose.waitForIdle()
        compose.onNodeWithText(context.getString(R.string.next_level)).assertExists()
        compose.onNodeWithText(title).assertDoesNotExist()
        assertNull(prompts.active.value)
        assertTrue(h.analytics.events.none { it.first == AnalyticsEvents.PRO_PROMPT_SHOWN })

        // Next level is tapped: R1. The sheet shows now, never a card there.
        compose.onNodeWithText(context.getString(R.string.next_level)).performClick()
        compose.waitUntil(10_000) { prompts.active.value != null }
        compose.waitForIdle()
        compose.onNodeWithText(title).assertExists()
        compose.onNodeWithText(cardTitle).assertDoesNotExist()
        assertEquals(1, h.analytics.events.count { it.first == AnalyticsEvents.PRO_PROMPT_SHOWN })
    }
}
