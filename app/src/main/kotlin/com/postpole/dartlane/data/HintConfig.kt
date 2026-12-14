package com.postpole.dartlane.data

/**
 * Where the daily free-hint count comes from: Remote Config key `dl_free_hints_per_day`
 * (see `RemoteHintConfig`). The allowance clamps whatever it returns to 1-10.
 */
interface HintConfig {
    val freePerDay: Int

    companion object {
        /** The Remote Config default. */
        const val DEFAULT_FREE_PER_DAY = 3
        const val MIN_FREE_PER_DAY = 1
        const val MAX_FREE_PER_DAY = 10
    }
}
