package com.postpole.dartlane.ui.game

/** The one place the board asks for vibration, so tests can see whether it was reached. */
interface HapticSeam {
    fun exit()
    fun bump()
}

/** Vibrates for [effect] through [seam], but only when the Haptics setting is on. */
fun performHaptic(effect: GameEffect, enabled: Boolean, seam: HapticSeam) {
    if (!enabled) return
    when (effect) {
        is GameEffect.Exit -> seam.exit()
        is GameEffect.Bump -> seam.bump()
        is GameEffect.Restore -> Unit
    }
}
