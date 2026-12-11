package com.postpole.dartlane.ui.game

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.postpole.dartlane.data.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

class HapticsSettingTest {
    @get:Rule val tmp = TemporaryFolder()

    private class RecordingSeam : HapticSeam {
        val calls = CopyOnWriteArrayList<String>()
        override fun exit() { calls.add("exit") }
        override fun bump() { calls.add("bump") }
    }

    private val exit = GameEffect.Exit(dartId = 3, travel = 4)
    private val bump = GameEffect.Bump(dartId = 1, blockerId = 2, gap = 0)

    @Test fun defaultIsTrue() = runBlocking {
        val repo = SettingsRepository(PreferenceDataStoreFactory.create { File(tmp.root, "s.preferences_pb") })
        assertTrue(repo.hapticsEnabled.first())
        repo.setHapticsEnabled(false)
        assertEquals(false, repo.hapticsEnabled.first())
    }

    @Test fun whenOff_theSeamIsNeverCalled() {
        val seam = RecordingSeam()
        performHaptic(exit, enabled = false, seam = seam)
        performHaptic(bump, enabled = false, seam = seam)
        assertTrue(seam.calls.isEmpty())
    }

    @Test fun whenOn_exitAndBumpReachTheSeam() {
        val seam = RecordingSeam()
        performHaptic(exit, enabled = true, seam = seam)
        performHaptic(bump, enabled = true, seam = seam)
        performHaptic(GameEffect.Restore(3), enabled = true, seam = seam)
        assertEquals(listOf("exit", "bump"), seam.calls.toList())
    }
}
