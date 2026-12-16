package com.postpole.dartlane.data

import com.postpole.dartlane.engine.MAX_LEVEL
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream

@RunWith(RobolectricTestRunner::class)
class BackupHardeningTest {
    private lateinit var env: ProgressTestEnv

    @Before fun setUp() {
        env = ProgressTestEnv()
    }

    @After fun tearDown() {
        env.close()
    }

    private fun row(level: Any, taps: Any = 3, bumps: Any = 0, hints: Any = 0, at: Any = 1) =
        """{"level":$level,"firstClearedAt":$at,"bestTaps":$taps,"bestBumps":$bumps,"hintsUsed":$hints}"""

    private fun file(
        results: String = "",
        saved: String = "null",
        app: String = "\"${BackupRepository.APP_ID}\"",
        format: String = "${BackupRepository.FORMAT}",
        extra: String = "",
    ) = """{"app":$app,"format":$format,"results":[$results],"savedGame":$saved$extra}"""

    private fun import(bytes: ByteArray): Int = runBlocking { env.backup.importJson(ByteArrayInputStream(bytes)) }

    private fun import(text: String): Int = import(text.toByteArray(Charsets.UTF_8))

    private fun results() = runBlocking { env.progress.allResults() }

    private fun seed(): List<LevelResult> {
        runBlocking { env.progress.recordClear(1, taps = 4, bumps = 0, hints = 0) }
        return results()
    }

    private fun assertRejected(label: String, bytes: ByteArray) {
        val before = seed()
        val savedBefore = runBlocking { env.progress.rawSavedGame() }
        assertThrows(label, InvalidBackupException::class.java) { import(bytes) }
        assertEquals(label, before, results())
        assertEquals(label, savedBefore, runBlocking { env.progress.rawSavedGame() })
    }

    @Test fun rejectedFiles_throwInvalidAndWriteNothing() {
        val good = row(5)
        val rejected = linkedMapOf(
            "empty" to "",
            "whitespace" to "   \n\t ",
            "truncated object" to file(results = good).dropLast(10),
            "null" to "null",
            "array instead of object" to "[]",
            "string for number" to file(results = row(5, taps = "\"abc\"")),
            "numeric string for number" to file(results = row(5, taps = "\"3\"")),
            "fraction for number" to file(results = row(5, taps = "3.5")),
            "long beyond int" to file(results = row(4_294_967_297L)),
            "null number" to file(results = row(5, taps = "null")),
            "level 0" to file(results = row(0)),
            "level 10000" to file(results = row(MAX_LEVEL + 1)),
            "level Int.MAX_VALUE" to file(results = row(Int.MAX_VALUE)),
            "negative level" to file(results = row(-1)),
            "negative taps" to file(results = row(5, taps = -1)),
            "negative bumps" to file(results = row(5, bumps = -1)),
            "negative hints" to file(results = row(5, hints = -1)),
            "valid row then invalid row" to file(results = good + "," + row(0)),
            "result not an object" to file(results = "7"),
            "results not an array" to """{"app":"${BackupRepository.APP_ID}","format":1,"results":{}}""",
            "format 2" to file(format = "2"),
            "format 0" to file(format = "0"),
            "format string" to file(format = "\"1\""),
            "wrong app" to file(app = "\"other\""),
            "missing app" to """{"format":1,"results":[]}""",
            "bad saved game" to file(results = good, saved = "\"junk\""),
            "saved game wrong type" to file(results = good, saved = "5"),
            "deeply nested" to "[".repeat(200_000),
        )
        rejected.forEach { (label, text) -> assertRejected(label, text.toByteArray(Charsets.UTF_8)) }
    }

    @Test fun invalidUtf8_isRejected() {
        val bytes = file(results = row(5)).toByteArray(Charsets.UTF_8)
        // 0xC3 0x28 is not a valid UTF-8 sequence; place it inside the saved game string.
        val bad = file(results = row(5), saved = "\"ab\u0000\u0000cd\"").toByteArray(Charsets.UTF_8)
        bad[bad.indexOf(0)] = 0xC3.toByte()
        bad[bad.indexOf(0)] = 0x28
        assertRejected("invalid utf-8 in string", bad)
        assertRejected("lone continuation byte", bytes + byteArrayOf(0x80.toByte()))
    }

    @Test fun oversizeFile_isRejectedWithoutReadingItAll() {
        seed()
        var served = 0L
        val endless = object : InputStream() {
            override fun read(): Int = 'x'.code.also { served++ }
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                b.fill('x'.code.toByte(), off, off + len)
                served += len
                return len
            }
        }
        assertThrows(InvalidBackupException::class.java) { runBlocking { env.backup.importJson(endless) } }
        assertTrue("read $served bytes", served <= BackupRepository.MAX_BACKUP_BYTES + 16 * 1024)

        val padded = file(results = row(5)) + " ".repeat(BackupRepository.MAX_BACKUP_BYTES)
        assertThrows(InvalidBackupException::class.java) { import(padded) }
        assertEquals(1, results().size)
    }

    @Test fun validFiles_importExactlyWhatIsValid() {
        assertEquals(0, import(file()))
        assertEquals(0, import(" \n" + file() + "\n "))
        assertEquals(1, import(file(results = row(5), extra = ""","future":{"a":[1,2]}""")))
        assertEquals(
            listOf(5),
            results().map { it.level },
        )
        // Boundary levels.
        assertEquals(2, import(file(results = row(1) + "," + row(MAX_LEVEL))))
        assertEquals(listOf(1, 5, MAX_LEVEL), results().map { it.level }.sorted())
        // Unknown extra field on a result is ignored.
        assertEquals(1, import(file(results = """{"level":6,"firstClearedAt":1,"bestTaps":2,"bestBumps":0,"hintsUsed":0,"x":true}""")))
    }

    @Test fun duplicateLevels_betterRunWins() {
        val text = file(results = row(7, taps = 9, bumps = 2, hints = 1, at = 500) + "," + row(7, taps = 4, bumps = 0, hints = 0, at = 900))
        assertEquals(2, import(text))
        assertEquals(listOf(LevelResult(7, 500, 4, 0, 0)), results())

        // The order inside the file does not matter.
        env.close()
        env = ProgressTestEnv()
        val reversed = file(results = row(7, taps = 4, bumps = 0, hints = 0, at = 900) + "," + row(7, taps = 9, bumps = 2, hints = 1, at = 500))
        import(reversed)
        assertEquals(listOf(LevelResult(7, 500, 4, 0, 0)), results())
    }

    @Test fun validSavedGame_isImported() {
        val chain = com.postpole.dartlane.engine.board(com.postpole.dartlane.engine.CHAIN)
        val other = ProgressTestEnv()
        try {
            runBlocking { other.progress.saveGame(3, playedState(chain, 1), 1) }
            val raw = runBlocking { other.progress.rawSavedGame() }!!
            assertEquals(0, import(file(saved = "\"$raw\"")))
            assertEquals(raw, runBlocking { env.progress.rawSavedGame() })
        } finally {
            other.close()
        }
    }

    @Test fun fullMainTrackExport_reimportsUnderTheCap() {
        val full = (1..MAX_LEVEL).map { LevelResult(it, 1_765_000_000_000L + it, 1_000_000 + it, 1_000_000 + it, 1_000_000 + it) }
        runBlocking { env.progress.mergeResults(full) }
        val out = ByteArrayOutputStream()
        assertEquals(MAX_LEVEL, runBlocking { env.backup.exportJson(out) })
        val bytes = out.toByteArray()
        assertTrue("export is ${bytes.size} bytes", bytes.size < BackupRepository.MAX_BACKUP_BYTES)

        val target = ProgressTestEnv()
        try {
            assertEquals(MAX_LEVEL, runBlocking { target.backup.importJson(ByteArrayInputStream(bytes)) })
            assertEquals(full, runBlocking { target.progress.allResults() }.sortedBy { it.level })
            assertNull(runBlocking { target.progress.rawSavedGame() })
        } finally {
            target.close()
        }
    }
}
