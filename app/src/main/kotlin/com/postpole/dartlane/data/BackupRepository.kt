package com.postpole.dartlane.data

import com.postpole.dartlane.BuildConfig
import com.postpole.dartlane.engine.MAX_LEVEL
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** The backup file is not valid, or was written by a newer app version. */
class InvalidBackupException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** A fully validated backup, ready to merge. */
internal data class ParsedBackup(val results: List<LevelResult>, val savedGame: String?)

/**
 * Versioned JSON backup of level results and the saved game. Works on plain streams; the UI
 * supplies them from the Storage Access Framework, so no storage permission is needed.
 *
 * Format 1: `{"app":<app id>,"format":1,"results":[{"level","firstClearedAt","bestTaps","bestBumps",
 * "hintsUsed"}],"savedGame":<string>|null}`.
 */
@Singleton
class BackupRepository @Inject constructor(
    private val progress: ProgressRepository,
    private val clock: Clock,
) {
    /** `<app>-progress-<yyyy-MM-dd>.json` */
    fun fileName(): String = "$APP_ID-progress-${LocalDate.now(clock)}.json"

    /** Writes the backup and returns the number of results exported. */
    suspend fun exportJson(out: OutputStream): Int {
        val results = progress.allResults()
        val json = JSONObject()
            .put("app", APP_ID)
            .put("format", FORMAT)
            .put(
                "results",
                JSONArray().apply {
                    results.forEach {
                        put(
                            JSONObject()
                                .put("level", it.level)
                                .put("firstClearedAt", it.firstClearedAt)
                                .put("bestTaps", it.bestTaps)
                                .put("bestBumps", it.bestBumps)
                                .put("hintsUsed", it.hintsUsed),
                        )
                    }
                },
            )
            .put("savedGame", progress.rawSavedGame() ?: JSONObject.NULL)
        out.write(json.toString().toByteArray(Charsets.UTF_8))
        out.flush()
        return results.size
    }

    /**
     * Merges the backup into this device. The file is fully parsed first, so an invalid file
     * changes nothing. Returns the number of results in the file.
     */
    suspend fun importJson(input: InputStream): Int {
        val backup = parse(decodeUtf8(readBounded(input)))
        progress.mergeResults(backup.results)
        backup.savedGame?.let { progress.importSavedGameIfAbsent(it) }
        return backup.results.size
    }

    /** Reads at most [MAX_BACKUP_BYTES]; a longer stream is rejected without being read to the end. */
    private fun readBounded(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            total += n
            if (total > MAX_BACKUP_BYTES) throw InvalidBackupException("Backup file is too large")
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    private fun decodeUtf8(bytes: ByteArray): String = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (e: CharacterCodingException) {
        throw InvalidBackupException("Backup file is not valid UTF-8", e)
    }

    /** An integral JSON number only: no numeric strings, no fractions, no silent truncation. */
    private fun JSONObject.strictLong(name: String): Long =
        when (val v = get(name)) {
            is Int -> v.toLong()
            is Long -> v
            else -> throw InvalidBackupException("Expected a whole number for $name")
        }

    private fun JSONObject.strictInt(name: String): Int {
        val v = strictLong(name)
        if (v !in Int.MIN_VALUE..Int.MAX_VALUE) throw InvalidBackupException("$name out of range")
        return v.toInt()
    }

    internal fun parse(text: String): ParsedBackup {
        try {
            return parseUnchecked(text)
        } catch (e: JSONException) {
            throw InvalidBackupException("Malformed backup file", e)
        } catch (e: StackOverflowError) {
            throw InvalidBackupException("Backup file is nested too deeply", null)
        }
    }

    private fun parseUnchecked(text: String): ParsedBackup {
        run {
            val root = JSONObject(text)
            if (root.opt("app") != APP_ID) throw InvalidBackupException("Not a progress backup")
            if (root.opt("format") != FORMAT) throw InvalidBackupException("Unsupported backup format")
            val array = root.getJSONArray("results")
            val results = List(array.length()) { i ->
                val o = array.getJSONObject(i)
                val result = LevelResult(
                    level = o.strictInt("level"),
                    firstClearedAt = o.strictLong("firstClearedAt"),
                    bestTaps = o.strictInt("bestTaps"),
                    bestBumps = o.strictInt("bestBumps"),
                    hintsUsed = o.strictInt("hintsUsed"),
                )
                if (result.level !in 1..MAX_LEVEL || result.bestTaps < 0 || result.bestBumps < 0 || result.hintsUsed < 0) {
                    throw InvalidBackupException("Result out of range")
                }
                result
            }
            val saved = root.opt("savedGame")
            val savedGame = when {
                saved == null || saved == JSONObject.NULL -> null
                saved is String && SavedGameCodec.parse(saved) != null -> saved
                else -> throw InvalidBackupException("Malformed saved game")
            }
            return ParsedBackup(results, savedGame)
        }
    }

    companion object {
        /** The app name part of the application id; the name never appears as a literal in code. */
        val APP_ID: String = BuildConfig.APPLICATION_ID.substringAfterLast('.')
        const val FORMAT = 1

        /** Largest backup accepted (5 MB); a full 9,999-level export is about 1 MB. */
        const val MAX_BACKUP_BYTES = 5 * 1024 * 1024
    }
}
