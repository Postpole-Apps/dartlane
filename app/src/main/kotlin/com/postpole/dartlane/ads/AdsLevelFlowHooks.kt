package com.postpole.dartlane.ads

import android.app.Activity
import com.postpole.dartlane.ui.game.LevelFlowHooks

/** The real [LevelFlowHooks]: the capped interstitial after a cleared level. */
class AdsLevelFlowHooks(private val interstitial: InterstitialController) : LevelFlowHooks {
    @Volatile private var last: ClearedLevel? = null

    override suspend fun onLevelCleared(level: Int, firstClear: Boolean) {
        val cleared = ClearedLevel(level, firstClear)
        last = cleared
        interstitial.onLevelCleared(cleared)
    }

    override suspend fun beforeLeavingCleared(activity: Activity, level: Int) {
        // A level this hook never saw cleared counts as a replay, which never shows an ad.
        val cleared = last?.takeIf { it.level == level } ?: ClearedLevel(level, firstClear = false)
        interstitial.showIfAllowed(activity, cleared)
    }
}
