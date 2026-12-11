package com.postpole.dartlane.ui.game

enum class HapticKind { Exit, Bump }

/** The one place that actually vibrates; the screen backs it with the view's haptic feedback. */
fun interface HapticSink {
    fun perform(kind: HapticKind)
}

/** Forwards a board effect to [sink] as a haptic, or does nothing when the player turned haptics off. */
fun dispatchHaptic(enabled: Boolean, effect: GameEffect, sink: HapticSink) {
    if (!enabled) return
    when (effect) {
        is GameEffect.Exit -> sink.perform(HapticKind.Exit)
        is GameEffect.Bump -> sink.perform(HapticKind.Bump)
        is GameEffect.Restore -> Unit
    }
}
