package com.postpole.dartlane.ui

import com.postpole.dartlane.data.LevelResult
import com.postpole.dartlane.ui.levels.levelsUiState
import org.junit.Assert.assertEquals
import org.junit.Test

class LevelsStateTest {
    private fun result(level: Int, bumps: Int) = LevelResult(level, 1_000, 5, bumps, 0)

    @Test fun mapsClearedCleanAndUnclearedLevels() {
        val state = levelsUiState(4, listOf(result(1, 0), result(2, 3), result(3, 0)), saved = null)
        assertEquals(setOf(1, 2, 3), state.cleared)
        assertEquals(setOf(1, 3), state.clean)
        assertEquals(4, state.currentLevel)
    }

    @Test fun noResults_hasNoCleanLevels() {
        val state = levelsUiState(1, emptyList(), saved = null)
        assertEquals(emptySet<Int>(), state.cleared)
        assertEquals(emptySet<Int>(), state.clean)
    }

    @Test fun allClearedWithBumps_hasNoCleanLevels() {
        val state = levelsUiState(3, listOf(result(1, 1), result(2, 2)), saved = null)
        assertEquals(emptySet<Int>(), state.clean)
    }
}
