package com.postpole.dartlane.ui.pro

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.postpole.dartlane.ads.ActivePrompt
import com.postpole.dartlane.ads.AdsConfigSource
import com.postpole.dartlane.ads.DismissMethod
import com.postpole.dartlane.ads.ProPromptCoordinator
import com.postpole.dartlane.ads.PromptSurface
import com.postpole.dartlane.ads.RestPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** What the game screen (sheet) and the Levels screen (card) need from [ProPromptCoordinator]. */
@HiltViewModel
class ProPromptViewModel @Inject constructor(
    private val coordinator: ProPromptCoordinator,
    private val config: AdsConfigSource,
) : ViewModel() {
    /** The sheet to show over the cleared card, or null. */
    val sheet: StateFlow<ActivePrompt?> = surface(PromptSurface.SHEET)

    /** The card to show on the Levels screen, or null. */
    val card: StateFlow<ActivePrompt?> = surface(PromptSurface.CARD)

    /** Play's `formattedPrice` of Pro, null while it loads. */
    val price: StateFlow<String?> = coordinator.price

    /** The number on the sheet title: the Remote Config threshold, not the player's exact count. */
    val threshold: Int get() = config.config.value.proPrompt.clearsThreshold

    private fun surface(surface: PromptSurface): StateFlow<ActivePrompt?> =
        coordinator.active.map { it?.takeIf { p -> p.surface == surface } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The Levels screen has settled (R2). Evaluates only when a game was just left. */
    fun onLevelsSettled() {
        coordinator.promptFor(RestPoint.LEVELS, coordinator.context())
    }

    fun onDismissed(method: DismissMethod) = coordinator.onDismissed(method)

    /** The button was tapped; returns the Pro screen trigger to open (`auto_<trigger>`), or null if nothing is showing. */
    fun onCta(): String? {
        val trigger = (sheet.value ?: card.value)?.trigger ?: return null
        coordinator.onCta()
        return trigger.proScreenTrigger
    }

    /** True once after a button tap: the waiting screen opens Pro instead of going on. */
    fun consumeCta(): Boolean = coordinator.consumeCta()

    fun onHidden(surface: PromptSurface) = coordinator.onSurfaceHidden(surface)
}
