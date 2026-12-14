package com.postpole.dartlane.ui.game

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.isToggleable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.postpole.dartlane.data.SettingsRepository
import com.postpole.dartlane.ui.settings.SoundSettingRow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class SoundTest {
    @get:Rule val tmp = TemporaryFolder()
    @get:Rule val compose = createComposeRule()

    private val exit = GameEffect.Exit(dartId = 3, travel = 4)
    private val bump = GameEffect.Bump(dartId = 1, blockerId = 2, gap = 0)

    private class FakePlayer : SoundPlayer {
        val played = mutableListOf<SoundEffect>()
        var releases = 0
        override fun play(effect: SoundEffect) { played.add(effect) }
        override fun release() { releases++ }
    }

    @Test fun soundFor_everyCombination() {
        for (enabled in listOf(true, false)) for (silent in listOf(true, false)) {
            val on = enabled && !silent
            assertEquals(if (on) SoundEffect.EXIT else null, soundFor(exit, enabled, silent))
            assertEquals(if (on) SoundEffect.BUMP else null, soundFor(bump, enabled, silent))
            assertNull(soundFor(GameEffect.Restore(3), enabled, silent))
        }
    }

    @Test fun defaultIsOn_andSetterPersists() = runBlocking {
        val repo = SettingsRepository(PreferenceDataStoreFactory.create { File(tmp.root, "s.preferences_pb") })
        assertTrue(repo.soundEnabled.first())
        repo.setSoundEnabled(false)
        assertEquals(false, repo.soundEnabled.first())
    }

    @Test fun session_releasesEachPlayerExactlyOnce() {
        val players = mutableListOf<FakePlayer>()
        val session = SoundSession(create = { FakePlayer().also(players::add) }, ringerSilent = { false })
        session.start()
        session.start()
        session.onEffect(exit, soundEnabled = true)
        session.stop()
        session.stop()
        assertEquals(1, players.size)
        assertEquals(listOf(SoundEffect.EXIT), players[0].played)
        assertEquals(1, players[0].releases)
        session.onEffect(bump, soundEnabled = true) // stopped: nothing plays, nothing crashes
        assertEquals(1, players[0].played.size)
        session.start()
        session.stop()
        assertEquals(2, players.size)
        assertEquals(1, players[1].releases)
    }

    @Test fun session_respectsSettingAndRinger() {
        val player = FakePlayer()
        var silent = true
        val session = SoundSession(create = { player }, ringerSilent = { silent })
        session.start()
        session.onEffect(exit, soundEnabled = true)
        silent = false
        session.onEffect(exit, soundEnabled = false)
        assertTrue(player.played.isEmpty())
        session.onEffect(bump, soundEnabled = true)
        assertEquals(listOf(SoundEffect.BUMP), player.played)
    }

    @Test fun settingsSwitch_togglesAndShowsState() {
        var checked by mutableStateOf(true)
        compose.setContent { SoundSettingRow(checked = checked, onCheckedChange = { checked = it }) }
        compose.onNodeWithText("Sound").assertExists()
        compose.onNode(isToggleable()).assertIsOn()
        compose.onNode(isToggleable()).performClick()
        compose.onNode(isToggleable()).assertIsOff()
        assertEquals(false, checked)
    }

    @Test fun wavIsWellFormed() {
        for (effect in SoundEffect.entries) {
            val bytes = synthesizeWav(effect)
            assertEquals("RIFF", String(bytes, 0, 4))
            assertEquals("WAVE", String(bytes, 8, 4))
            assertTrue(bytes.size > 44)
        }
    }
}
