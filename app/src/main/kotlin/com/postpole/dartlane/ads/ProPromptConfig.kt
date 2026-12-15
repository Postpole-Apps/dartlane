package com.postpole.dartlane.ads

/**
 * The automatic Pro prompt settings after clamping. The defaults are the Remote Config defaults, so
 * `ProPromptConfig()` is what applies until the first fetch and when a fetch fails.
 */
data class ProPromptConfig(
    /** Kill switch (`pro_auto_prompt_enabled`). */
    val enabled: Boolean = true,
    /** `pro_auto_prompt_min_session`, clamped to 2..10. */
    val minSession: Int = DEFAULT_MIN_SESSION,
    /** `dl_auto_clears_threshold`, clamped to 20..80. */
    val clearsThreshold: Int = DEFAULT_CLEARS_THRESHOLD,
) {
    /** The earliest session for a sheet: the remote value, but never before session 3. */
    val sheetMinSession: Int get() = maxOf(SHEET_FLOOR_SESSION, minSession.coerceIn(MIN_SESSION_RANGE))

    companion object {
        const val DEFAULT_MIN_SESSION = 3
        const val DEFAULT_CLEARS_THRESHOLD = 30
        const val SHEET_FLOOR_SESSION = 3
        val MIN_SESSION_RANGE = 2..10
        val CLEARS_THRESHOLD_RANGE = 20..80

        /** Builds the config from raw Remote Config strings; a bad value uses its default, a number out of range is clamped. */
        fun from(raw: Map<String, String>): ProPromptConfig {
            fun int(key: String, default: Int, range: IntRange): Int =
                raw[key]?.trim()?.toLongOrNull()?.coerceIn(range.first.toLong(), range.last.toLong())?.toInt() ?: default
            return ProPromptConfig(
                enabled = when (raw[ConfigKeys.PRO_AUTO_PROMPT_ENABLED]?.trim()?.lowercase()) {
                    "false" -> false
                    else -> true
                },
                minSession = int(ConfigKeys.PRO_AUTO_PROMPT_MIN_SESSION, DEFAULT_MIN_SESSION, MIN_SESSION_RANGE),
                clearsThreshold = int(ConfigKeys.AUTO_CLEARS_THRESHOLD, DEFAULT_CLEARS_THRESHOLD, CLEARS_THRESHOLD_RANGE),
            )
        }
    }
}
