package com.postpole.dartlane.data

import com.postpole.dartlane.engine.GameState
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
class BackupRepositoryTest {
    private lateinit var source: ProgressTestEnv
    private lateinit var target: ProgressTestEnv

    @Before fun setUp() {
        source = ProgressTestEnv()
        target = ProgressTestEnv()
    }

    @After fun tearDown() {
        source.close()
        target.close()
    }

    private fun export(env: ProgressTestEnv): String =
        ByteArrayOutputStream().also { out -> runBlocking { env.backup.exportJson(out) } }.toString(Charsets.UTF_8)

    private fun import(env: ProgressTestEnv, text: String): Int =
        runBlocking { env.backup.importJson(ByteArrayInputStream(text.toByteArray())) }

    private fun results(env: ProgressTestEnv) = runBlocking { env.progress.allResults() }

    @Test fun roundTrip_restoresResultsAndSavedGame() = runBlocking {
        source.clock.now = 500
        source.progress.recordClear(1, taps = 6, bumps = 1, hints = 2)
        source.progress.recordClear(2, taps = 4, bumps = 0, hints = 0)
        source.progress.saveGame(3, playedState(com.postpole.dartlane.engine.board(com.postpole.dartlane.engine.CHAIN), 1), 1)

        val json = export(source)
        assertEquals(2, import(target, json))

        assertEquals(results(source), results(target))
        assertEquals(source.progress.rawSavedGame(), target.progress.rawSavedGame())
    }

    @Test fun export_hasAppFormatAndFileName() {
        val json = export(source)
        assertTrue(json, json.startsWith("""{"app":"dartlane","format":1,"results":[]"""))
        assertTrue(json, json.endsWith(""""savedGame":null}"""))
        source.clock.now = 1_765_000_000_000 // 2025-12-06 UTC
        assertEquals("dartlane-progress-2025-12-06.json", source.backup.fileName())
    }

    @Test fun merge_keepsBetterRunAndEarlierFirstClear() = runBlocking {
        source.clock.now = 9_000
        source.progress.recordClear(1, taps = 5, bumps = 0, hints = 0) // better run, later first clear
        source.progress.recordClear(2, taps = 5, bumps = 0, hints = 0)
        target.clock.now = 2_000
        target.progress.recordClear(1, taps = 9, bumps = 2, hints = 1) // worse run, earlier first clear
        target.clock.now = 20_000
        target.progress.recordClear(2, taps = 3, bumps = 0, hints = 0) // better than the file's

        import(target, export(source))

        val merged = results(target).associateBy { it.level }
        assertEquals(LevelResult(1, 2_000, 5, 0, 0), merged.getValue(1))
        assertEquals(LevelResult(2, 9_000, 3, 0, 0), merged.getValue(2))
    }

    @Test fun invalidFiles_changeNothing() = runBlocking {
        target.progress.recordClear(1, 4, 0, 0)
        val before = results(target)
        listOf(
            "not json",
            """{"app":"other","format":1,"results":[],"savedGame":null}""",
            """{"app":"dartlane","format":2,"results":[],"savedGame":null}""",
            """{"app":"dartlane","format":1,"results":[{"level":2}],"savedGame":null}""",
            """{"app":"dartlane","format":1,"results":[{"level":0,"firstClearedAt":1,"bestTaps":1,"bestBumps":0,"hintsUsed":0}],"savedGame":null}""",
            """{"app":"dartlane","format":1,"results":[{"level":5,"firstClearedAt":1,"bestTaps":1,"bestBumps":0,"hintsUsed":0}],"savedGame":"junk"}""",
        ).forEach { bad ->
            assertThrows(bad, InvalidBackupException::class.java) { import(target, bad) }
        }
        assertEquals(before, results(target))
        assertEquals(null, target.progress.rawSavedGame())
    }

    @Test fun existingSavedGame_isNotOverwritten() = runBlocking {
        val chain = com.postpole.dartlane.engine.board(com.postpole.dartlane.engine.CHAIN)
        source.progress.saveGame(7, GameState.start(chain), 0)
        target.progress.saveGame(9, playedState(chain, 1), 0)
        val existing = target.progress.rawSavedGame()

        import(target, export(source))

        assertEquals(existing, target.progress.rawSavedGame())
    }
}
