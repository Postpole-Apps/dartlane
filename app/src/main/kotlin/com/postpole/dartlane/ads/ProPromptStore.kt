package com.postpole.dartlane.ads

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import java.time.Instant

/** Persists everything the automatic Pro prompts need (DataStore `settings`). No counts are ever logged. */
class ProPromptStore(private val dataStore: DataStore<Preferences>) {

    suspend fun state(): ProPromptState = read(dataStore.data.first())

    private fun read(prefs: Preferences): ProPromptState = ProPromptState(
        lastSheetAt = prefs[LAST_SHEET]?.let(Instant::ofEpochMilli),
        lastCardAt = prefs[LAST_CARD]?.let(Instant::ofEpochMilli),
        sheetDismissals = prefs[SHEET_DISMISSALS] ?: 0,
        cardDismissals = PromptTrigger.entries.associateWith { prefs[cardDismissals(it)] ?: 0 }.filterValues { it > 0 },
        cardLastDismissedAt = PromptTrigger.entries
            .mapNotNull { t -> prefs[cardDismissedAt(t)]?.let { t to Instant.ofEpochMilli(it) } }.toMap(),
        lastHardGateAt = prefs[LAST_HARD_GATE]?.let(Instant::ofEpochMilli),
        clearsMilestoneDone = prefs[CLEARS_DONE] ?: false,
        pending = decode(prefs[PENDING]),
    )

    /** The milestone fires once ever. Returns true when this call was the one that fired it. */
    suspend fun fireClearsMilestone(at: Instant): Boolean {
        var fired = false
        dataStore.edit {
            if (it[CLEARS_DONE] == true) return@edit
            fired = true
            it[CLEARS_DONE] = true
            it[PENDING] = encode(decode(it[PENDING]).filter { p -> p.trigger != PromptTrigger.CLEARS_MILESTONE } +
                PendingPrompt(PromptTrigger.CLEARS_MILESTONE, at))
        }
        return fired
    }

    /** A completed chapter replaces an older pending chapter prompt: at most one is pending. */
    suspend fun fireChapterComplete(chapter: Int, at: Instant) {
        dataStore.edit {
            it[PENDING] = encode(decode(it[PENDING]).filter { p -> p.trigger != PromptTrigger.CHAPTER_COMPLETE } +
                PendingPrompt(PromptTrigger.CHAPTER_COMPLETE, at, chapter))
        }
    }

    suspend fun removePending(trigger: PromptTrigger) {
        dataStore.edit { it[PENDING] = encode(decode(it[PENDING]).filter { p -> p.trigger != trigger }) }
    }

    /** Drops every pending prompt older than [ttl] before [now]. */
    suspend fun dropExpired(now: Instant, ttl: java.time.Duration) {
        dataStore.edit {
            it[PENDING] = encode(decode(it[PENDING]).filter { p -> java.time.Duration.between(p.firedAt, now) <= ttl })
        }
    }

    suspend fun clearPending() {
        dataStore.edit { it.remove(PENDING) }
    }

    suspend fun recordShown(surface: PromptSurface, at: Instant) {
        dataStore.edit { it[if (surface == PromptSurface.SHEET) LAST_SHEET else LAST_CARD] = at.toEpochMilli() }
    }

    suspend fun recordDismissed(trigger: PromptTrigger, surface: PromptSurface, at: Instant) {
        dataStore.edit {
            when (surface) {
                PromptSurface.SHEET -> it[SHEET_DISMISSALS] = (it[SHEET_DISMISSALS] ?: 0) + 1
                PromptSurface.CARD -> {
                    it[cardDismissals(trigger)] = (it[cardDismissals(trigger)] ?: 0) + 1
                    it[cardDismissedAt(trigger)] = at.toEpochMilli()
                }
            }
        }
    }

    suspend fun recordHardGate(at: Instant) {
        dataStore.edit { it[LAST_HARD_GATE] = at.toEpochMilli() }
    }

    private fun encode(pending: List<PendingPrompt>): String =
        pending.joinToString(";") { "${it.trigger.code}:${it.chapter}:${it.firedAt.toEpochMilli()}" }

    private fun decode(raw: String?): List<PendingPrompt> = raw.orEmpty().split(';').mapNotNull { entry ->
        val parts = entry.split(':')
        if (parts.size != 3) return@mapNotNull null
        val trigger = PromptTrigger.fromCode(parts[0]) ?: return@mapNotNull null
        val chapter = parts[1].toIntOrNull() ?: return@mapNotNull null
        val at = parts[2].toLongOrNull() ?: return@mapNotNull null
        PendingPrompt(trigger, Instant.ofEpochMilli(at), chapter)
    }

    private companion object {
        val LAST_SHEET = longPreferencesKey("pro_prompt_last_sheet")
        val LAST_CARD = longPreferencesKey("pro_prompt_last_card")
        val SHEET_DISMISSALS = intPreferencesKey("pro_prompt_sheet_dismissals")
        val LAST_HARD_GATE = longPreferencesKey("pro_prompt_last_hard_gate")
        val CLEARS_DONE = booleanPreferencesKey("pro_prompt_clears_done")
        val PENDING = stringPreferencesKey("pro_prompt_pending")
        fun cardDismissals(t: PromptTrigger) = intPreferencesKey("pro_prompt_card_dismissals_${t.code}")
        fun cardDismissedAt(t: PromptTrigger) = longPreferencesKey("pro_prompt_card_dismissed_at_${t.code}")
    }
}
