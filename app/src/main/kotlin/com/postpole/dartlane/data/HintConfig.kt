package com.postpole.dartlane.data

import javax.inject.Inject

/** Where the free-hints-per-day number comes from. Issue 07 replaces the binding with Remote Config. */
interface HintConfig {
    /** Raw value; [HintAllowance] clamps it to [MIN_FREE_PER_DAY]..[MAX_FREE_PER_DAY]. */
    fun freePerDay(): Int

    companion object {
        const val DEFAULT_FREE_PER_DAY = 3 // A guess to tune (RC key dl_free_hints_per_day).
        const val MIN_FREE_PER_DAY = 1
        const val MAX_FREE_PER_DAY = 10
    }
}

class DefaultHintConfig @Inject constructor() : HintConfig {
    override fun freePerDay(): Int = HintConfig.DEFAULT_FREE_PER_DAY
}
