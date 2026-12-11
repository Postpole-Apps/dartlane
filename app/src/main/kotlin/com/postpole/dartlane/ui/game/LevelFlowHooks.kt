package com.postpole.dartlane.ui.game

import android.app.Activity
import javax.inject.Inject

/** Plug points for what happens around the level-cleared card. Nothing else on the screen may show ads or prompts. */
interface LevelFlowHooks {
    /** Called once when the cleared card shows. */
    suspend fun onLevelCleared(level: Int)

    /** Called when Next level or Levels is tapped; navigation happens after it returns. */
    suspend fun beforeLeavingCleared(activity: Activity, level: Int)
}

class DefaultLevelFlowHooks @Inject constructor() : LevelFlowHooks {
    override suspend fun onLevelCleared(level: Int) = Unit

    override suspend fun beforeLeavingCleared(activity: Activity, level: Int) = Unit
}
