package com.postpole.dartlane.ui.theme

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.stringPreferencesKey
import com.postpole.dartlane.data.BoardThemeStore
import com.postpole.dartlane.data.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class BoardThemeGateTest {
    @get:Rule val tmp = TemporaryFolder()

    private class FakeStore(initial: BoardTheme = BoardTheme.SLATE) : BoardThemeStore {
        val stored = MutableStateFlow(initial)
        override val boardTheme: Flow<BoardTheme> = stored

        override suspend fun setBoardTheme(theme: BoardTheme) {
            stored.value = theme
        }
    }

    @Test fun freeUser_selectingMoss_isAHardGate_andTheThemeIsUnchanged() = runBlocking {
        val store = FakeStore()
        val controller = BoardThemeController(store, MutableStateFlow(false))
        val result = controller.select(BoardTheme.MOSS, isPro = false)
        assertEquals(ThemeSelection.Locked("theme_locked"), result)
        assertEquals(BoardTheme.SLATE, store.stored.value)
        assertEquals(BoardTheme.SLATE, controller.effective.first())
    }

    @Test fun freeUser_canStillSelectSlate() = runBlocking {
        val store = FakeStore(BoardTheme.SLATE)
        val controller = BoardThemeController(store, MutableStateFlow(false))
        assertEquals(ThemeSelection.Saved, controller.select(BoardTheme.SLATE, isPro = false))
    }

    @Test fun proUser_selectingMoss_isSaved() = runBlocking {
        val store = FakeStore()
        val controller = BoardThemeController(store, MutableStateFlow(true))
        assertEquals(ThemeSelection.Saved, controller.select(BoardTheme.MOSS, isPro = true))
        assertEquals(BoardTheme.MOSS, store.stored.value)
        assertEquals(BoardTheme.MOSS, controller.effective.first())
    }

    @Test fun refund_fallsBackToSlate_keepsTheKey_andRepurchaseRestoresIt() = runBlocking {
        val store = FakeStore(BoardTheme.DUSK)
        val pro = MutableStateFlow(true)
        val controller = BoardThemeController(store, pro)
        assertEquals(BoardTheme.DUSK, controller.effective.first())

        pro.value = false
        assertEquals(BoardTheme.SLATE, controller.effective.first())
        assertEquals("the stored choice is kept", BoardTheme.DUSK, store.stored.value)

        pro.value = true
        assertEquals(BoardTheme.DUSK, controller.effective.first())
    }

    @Test fun settingsRepository_defaultsToSlate_andStoresTheBoardThemeKey() = runBlocking {
        val dataStore = PreferenceDataStoreFactory.create { File(tmp.root, "s.preferences_pb") }
        val repo = SettingsRepository(dataStore)
        assertEquals(BoardTheme.SLATE, repo.boardTheme.first())
        repo.setBoardTheme(BoardTheme.INK)
        assertEquals(BoardTheme.INK, repo.boardTheme.first())
        assertEquals("INK", dataStore.data.first()[stringPreferencesKey("board_theme")])
    }

    @Test fun unknownStoredName_meansSlate() {
        assertEquals(BoardTheme.SLATE, BoardTheme.fromName("nope"))
        assertEquals(BoardTheme.SLATE, BoardTheme.fromName(null))
    }
}
