package com.postpole.dartlane.ui.game

import com.postpole.dartlane.analytics.AnalyticsEvents
import com.postpole.dartlane.engine.LevelBand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GameEventsTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private val allowedKeys = setOf("level_band", "resumed", "clean", "replay", "source")
    private val yesNo = setOf("yes", "no")
    private val sources = setOf("free", "intro")
    private val bands = LevelBand.entries.map { it.code }.toSet()

    private fun assertEnumsOnly(events: List<LoggedEvent>) {
        for (event in events) {
            assertTrue("${event.name} has keys ${event.params.keys}", event.params.keys.all { it in allowedKeys })
            for ((key, value) in event.params) {
                assertTrue("$key=$value is not a string", value is String)
                val text = value as String
                assertNull("$key=$text is numeric", text.toDoubleOrNull())
                when (key) {
                    "level_band" -> assertTrue("$text is not a band", text in bands)
                    "source" -> assertTrue("$key=$text", text in sources)
                    else -> assertTrue("$key=$text", text in yesNo)
                }
            }
        }
    }

    @Test fun hintUsedAndHintsOut_carryOnlyEnumParams() = runTest(dispatcher) {
        val analytics = RecordingAnalytics()
        val budget = FakeHintBudget(initial = 1)
        val vm = newGameViewModel(level = 12, analytics = analytics, hintBudget = budget)
        advanceUntilIdle()
        vm.onHint() // free
        advanceUntilIdle()
        vm.onTap(3) // clears the hint
        vm.onHint() // none left
        advanceUntilIdle()
        val intro = newGameViewModel(level = 2, analytics = analytics)
        advanceUntilIdle()
        intro.onHint()
        advanceUntilIdle()

        val events = analytics.events.filter { it.name != AnalyticsEvents.LEVEL_START }
        assertEquals(
            listOf(AnalyticsEvents.HINT_USED, AnalyticsEvents.HINTS_OUT, AnalyticsEvents.HINT_USED),
            events.map { it.name },
        )
        assertEnumsOnly(events)
        assertEquals(mapOf("level_band" to "11_50", "source" to "free"), events[0].params)
        assertEquals(mapOf("level_band" to "11_50"), events[1].params)
        assertEquals(mapOf("level_band" to "1_10", "source" to "intro"), events[2].params)
        assertEquals("hint_used", AnalyticsEvents.HINT_USED)
        assertEquals("hints_out", AnalyticsEvents.HINTS_OUT)
    }

    @Test fun repeatedHintTap_doesNotConsumeOrLogAgain() = runTest(dispatcher) {
        val analytics = RecordingAnalytics()
        val budget = FakeHintBudget(initial = 3)
        val vm = newGameViewModel(level = 12, analytics = analytics, hintBudget = budget)
        advanceUntilIdle()
        vm.onHint()
        advanceUntilIdle()
        val tick = vm.state.value!!.hintTick
        vm.onHint()
        advanceUntilIdle()
        assertEquals(1, budget.consumed.get())
        assertEquals(1, analytics.events.count { it.name == AnalyticsEvents.HINT_USED })
        assertEquals(tick + 1, vm.state.value!!.hintTick)
        assertEquals(3, vm.state.value!!.hintDartId)
        assertEquals(1, vm.state.value!!.let { 3 - (it.hintsLeft ?: 3) })
        vm.onUndo() // nothing to undo, but a tap must clear the hint
        vm.onTap(3)
        assertEquals(null, vm.state.value!!.hintDartId)
    }

    @Test fun doubleTapWhileConsumeSuspends_usesOnlyOneHint() = runTest(dispatcher) {
        val analytics = RecordingAnalytics()
        val budget = FakeHintBudget(initial = 3, consumeDelayMs = 100)
        val vm = newGameViewModel(level = 12, analytics = analytics, hintBudget = budget)
        advanceUntilIdle()
        vm.onHint()
        vm.onHint() // back-to-back, the first consume() is still suspended
        advanceUntilIdle()
        assertEquals(1, budget.consumed.get())
        assertEquals(1, analytics.events.count { it.name == AnalyticsEvents.HINT_USED })
        assertEquals(2, vm.state.value!!.hintsLeft)
        assertEquals(3, vm.state.value!!.hintDartId)
        // A third tap, once the hint is shown, is still a repeat.
        vm.onHint()
        advanceUntilIdle()
        assertEquals(1, budget.consumed.get())
    }

    @Test fun startCompleteAndRestart_carryOnlyEnumParams()= runTest(dispatcher) {
        val analytics = RecordingAnalytics()
        val vm = newGameViewModel(level = 12, analytics = analytics)
        advanceUntilIdle()
        vm.onTap(3)
        vm.onRestart()
        CHAIN_SOLUTION.forEach { vm.onTap(it) }
        advanceUntilIdle()

        val events = analytics.events.toList()
        assertEquals(
            listOf(AnalyticsEvents.LEVEL_START, AnalyticsEvents.LEVEL_RESTART, AnalyticsEvents.LEVEL_COMPLETE),
            events.map { it.name },
        )
        assertEnumsOnly(events)
        assertEquals(mapOf("level_band" to "11_50", "resumed" to "no"), events[0].params)
        assertEquals(1, events.count { it.name == AnalyticsEvents.LEVEL_START })
        assertEquals(mapOf("level_band" to "11_50"), events[1].params)
        assertEquals(mapOf("level_band" to "11_50", "clean" to "no", "replay" to "no"), events[2].params)
    }

    private class RecordingSignals : com.postpole.dartlane.ads.ProPromptSignals {
        val firstClears = java.util.concurrent.CopyOnWriteArrayList<Int>()
        val chapters = java.util.concurrent.CopyOnWriteArrayList<Int>()
        val left = java.util.concurrent.atomic.AtomicInteger(0)
        override suspend fun onFirstClear(totalFirstClears: Int) {
            firstClears += totalFirstClears
        }
        override suspend fun onChapterComplete(chapter: Int) {
            chapters += chapter
        }
        override suspend fun onHardGateShown() = Unit
        override fun onGameLeft() {
            left.incrementAndGet()
        }
    }

    @Test fun firstClearAndChapterComplete_goToThePromptsAndAreNeverLogged() = runTest(dispatcher) {
        val analytics = RecordingAnalytics()
        val signals = RecordingSignals()
        val inner = FakeProgress()
        val progress = object : com.postpole.dartlane.data.GameProgress by inner {
            override suspend fun clearedLevels(track: com.postpole.dartlane.engine.Track): Set<Int> =
                if (track == com.postpole.dartlane.engine.Track.MAIN) (1..50).toSet() else setOf(1, 2)
        }
        val vm = newGameViewModel(level = 12, progress = progress, analytics = analytics, prompts = signals)
        advanceUntilIdle()
        CHAIN_SOLUTION.forEach { vm.onTap(it) }
        advanceUntilIdle()

        // Main + Expert first clears (50 + 2) and the finished chapter 1 reach the prompts only.
        assertEquals(listOf(52), signals.firstClears.toList())
        assertEquals(listOf(1), signals.chapters.toList())
        assertEnumsOnly(analytics.events.toList())
        assertTrue(analytics.events.none { it.name.startsWith("pro_prompt") })

        // A replay is not a first clear.
        val replay = newGameViewModel(level = 7, progress = FakeProgress(alreadyCleared = setOf(7)), prompts = signals)
        advanceUntilIdle()
        listOf(3, 2, 1, 4).forEach { replay.onTap(it) }
        advanceUntilIdle()
        assertEquals(1, signals.firstClears.size)
    }

    @Test fun cleanReplayAndResumedAreReportedAsYes() = runTest(dispatcher) {
        val analytics = RecordingAnalytics()
        val progress = FakeProgress(alreadyCleared = setOf(7))
        val first = newGameViewModel(level = 7, progress = progress, analytics = analytics)
        advanceUntilIdle()
        first.onTap(3)
        first.onStop()
        advanceUntilIdle()
        val resumed = newGameViewModel(level = 7, progress = progress, analytics = analytics)
        advanceUntilIdle()
        listOf(2, 1, 4).forEach { resumed.onTap(it) }
        advanceUntilIdle()

        val events = analytics.events.toList()
        assertEnumsOnly(events)
        assertEquals("yes", events[1].params["resumed"])
        assertEquals(mapOf("level_band" to "1_10", "clean" to "yes", "replay" to "yes"), events.last().params)
    }
}
