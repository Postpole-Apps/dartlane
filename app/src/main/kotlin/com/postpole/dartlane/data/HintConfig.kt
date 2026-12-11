package com.postpole.dartlane.data

/**
 * Where the daily free-hint count comes from. Until Remote Config is added (key
 * `dl_free_hints_per_day`) a constant is used; the allowance clamps whatever it returns to 1-10.
 */
interface HintConfig {
    val freePerDay: Int

    companion object {
        /** A guess to tune. */
        const val DEFAULT_FREE_PER_DAY = 3
        const val MIN_FREE_PER_DAY = 1
        const val MAX_FREE_PER_DAY = 10
    }
}

class DefaultHintConfig : HintConfig {
    override val freePerDay: Int = HintConfig.DEFAULT_FREE_PER_DAY
}
