package com.postpole.dartlane.ui.game

import kotlin.math.roundToLong

const val EXIT_FADE_MS = 80
const val BUMP_TINT_MS = 150L
const val RESTORE_FADE_MS = 150

/** Slide-out time for a dart that travels [travel] cells: 55 ms per cell, within 160..450 ms. */
fun exitDurationMs(travel: Int): Long = (travel * 55L).coerceIn(160L, 450L)

/** Forward-slide time of a bump against a blocker [gap] empty cells away: within 110..300 ms. */
fun bumpDurationMs(gap: Int): Long = ((gap + 0.25) * 70).roundToLong().coerceIn(110L, 300L)
