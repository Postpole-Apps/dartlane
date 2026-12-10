package com.postpole.dartlane.data

import com.postpole.dartlane.BuildConfig
import com.postpole.dartlane.engine.MAX_LEVEL
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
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
        val backup = parse(input.readBytes().toString(Charsets.UTF_8))
        progress.mergeResults(backup.results)
        backup.savedGame?.let { progress.importSavedGameIfAbsent(it) }
        return backup.results.size
    }

    internal fun parse(text: String): ParsedBackup {
        try {
            val root = JSONObject(text)
            if (root.opt("app") != APP_ID) throw InvalidBackupException("Not a progress backup")
            if (root.opt("format") != FORMAT) throw InvalidBackupException("Unsupported backup format")
            val array = root.getJSONArray("results")
            val results = List(array.length()) { i ->
                val o = array.getJSONObject(i)
                val result = LevelResult(
                    level = o.getInt("level"),
                    firstClearedAt = o.getLong("firstClearedAt"),
                    bestTaps = o.getInt("bestTaps"),
                    bestBumps = o.getInt("bestBumps"),
                    hintsUsed = o.getInt("hintsUsed"),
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
        } catch (e: JSONException) {
            throw InvalidBackupException("Malformed backup file", e)
        }
    }

    companion object {
        /** The app name part of the application id; the name never appears as a literal in code. */
        val APP_ID: String = BuildConfig.APPLICATION_ID.substringAfterLast('.')
        const val FORMAT = 1
    }
}
