package com.postpole.dartlane.ui.game

import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.postpole.dartlane.analytics.AnalyticsEvents
import com.postpole.dartlane.ui.theme.DartlaneTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Rotating the phone recreates the activity. The game's view model must survive it, so the board,
 * the tap/bump/hint counts and the undo stack are the same afterwards, and the level is not started
 * (and `level_start` not logged) a second time.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class GameRotationTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val analytics = RecordingAnalytics()
    private val progress = FakeProgress()
    private var created = 0

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    /** Held by the activity's ViewModelStore, which survives recreation, like the Hilt view model. */
    private fun viewModel(): GameViewModel {
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                created++
                return newGameViewModel(level = 1, progress = progress, analytics = analytics) as T
            }
        }
        return ViewModelProvider(rule.activity, factory)[GameViewModel::class.java]
    }

    private fun show(): GameViewModel {
        val vm = viewModel()
        rule.setContent {
            DartlaneTheme(darkTheme = false) {
                val state by vm.state.collectAsState()
                GameContent(
                    level = 1,
                    state = state,
                    effects = emptyFlow(),
                    reducedMotion = true,
                    onBack = {},
                    onTap = vm::onTap,
                    onUndo = vm::onUndo,
                    onRestart = vm::onRestart,
                    onNext = {},
                    onLevels = {},
                    onHint = vm::onHint,
                )
            }
        }
        return vm
    }

    private fun recreate() = rule.activityRule.scenario.recreate()

    @Test fun rotationMidLevel_keepsBoardCountsAndUndoStack() {
        val first = show()
        rule.waitForIdle()
        // A bump, two exits, an undo and a hint: every kind of state the level holds.
        rule.runOnIdle {
            first.onTap(1)
            first.onTap(3)
            first.onTap(2)
            first.onUndo()
            first.onHint()
        }
        rule.waitForIdle()
        val before = first.state.value!!
        assertEquals(setOf(1, 2, 4), before.remaining)
        assertEquals(3, before.taps)
        assertEquals(1, before.bumps)
        assertTrue(before.canUndo)
        assertTrue(before.hintDartId != null)
        rule.runOnIdle { first.onStop() }
        val saved = progress.saves.last().second
        assertEquals(listOf(3), saved.exitOrder)
        assertEquals(1, saved.hints)

        recreate()
        val second = show()
        rule.waitForIdle()

        assertSame("the view model must survive the recreation", first, second)
        assertEquals(1, created)
        val after = second.state.value!!
        assertEquals(before, after)
        assertEquals(before.board, after.board)
        assertEquals(before.taps, after.taps)
        assertEquals(before.bumps, after.bumps)
        assertEquals(before.hintDartId, after.hintDartId)

        // The undo stack is the same: undoing brings back the same dart, then nothing is left to undo.
        rule.runOnIdle { second.onUndo() }
        assertEquals(setOf(1, 2, 3, 4), second.state.value!!.remaining)
        assertFalse(second.state.value!!.canUndo)
    }

    @Test fun rotation_doesNotLogLevelStartAgain() {
        show()
        rule.waitForIdle()
        assertEquals(1, analytics.events.count { it.name == AnalyticsEvents.LEVEL_START })
        repeat(3) {
            recreate()
            show()
            rule.waitForIdle()
        }
        assertEquals(1, analytics.events.count { it.name == AnalyticsEvents.LEVEL_START })
        assertEquals(1, created)
    }
}
