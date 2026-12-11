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

    private val allowedKeys = setOf("level_band", "resumed", "clean", "replay")
    private val yesNo = setOf("yes", "no")
    private val bands = LevelBand.entries.map { it.code }.toSet()

    private fun assertEnumsOnly(events: List<LoggedEvent>) {
        for (event in events) {
            assertTrue("${event.name} has keys ${event.params.keys}", event.params.keys.all { it in allowedKeys })
            for ((key, value) in event.params) {
                assertTrue("$key=$value is not a string", value is String)
                val text = value as String
                assertNull("$key=$text is numeric", text.toDoubleOrNull())
                if (key == "level_band") assertTrue("$text is not a band", text in bands) else assertTrue("$key=$text", text in yesNo)
            }
        }
    }

    @Test fun startCompleteAndRestart_carryOnlyEnumParams() = runTest(dispatcher) {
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
        assertEquals(mapOf("level_band" to "11_50"), events[1].params)
        assertEquals(mapOf("level_band" to "11_50", "clean" to "no", "replay" to "no"), events[2].params)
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
