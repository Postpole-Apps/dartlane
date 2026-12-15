package com.postpole.dartlane.ads

import android.app.Activity
import com.postpole.dartlane.ui.game.LevelFlowHooks

/**
 * The real [LevelFlowHooks]. Leaving the cleared card is rest point R1: the Pro prompt is asked
 * first, and a shown sheet (waited for until it closes) means no interstitial; otherwise the capped
 * interstitial runs as before.
 */
class AdsLevelFlowHooks(
    private val interstitial: InterstitialController,
    private val prompts: ProPromptCoordinator? = null,
) : LevelFlowHooks {
    @Volatile private var last: ClearedLevel? = null

    override suspend fun onLevelCleared(level: Int, firstClear: Boolean) {
        val cleared = ClearedLevel(level, firstClear)
        last = cleared
        interstitial.onLevelCleared(cleared)
    }

    override suspend fun beforeLeavingCleared(activity: Activity, level: Int) {
        if (prompts != null) {
            val shown = prompts.evaluate(RestPoint.CLEARED, prompts.context())
            if (shown != null) {
                prompts.awaitClosed()
                return
            }
        }
        // A level this hook never saw cleared counts as a replay, which never shows an ad.
        val cleared = last?.takeIf { it.level == level } ?: ClearedLevel(level, firstClear = false)
        interstitial.showIfAllowed(activity, cleared)
    }
}
