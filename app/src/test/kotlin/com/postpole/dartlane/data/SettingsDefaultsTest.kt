package com.postpole.dartlane.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SettingsDefaultsTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun dynamicColorIsOffOnFreshStore() = runBlocking {
        val repo = SettingsRepository(PreferenceDataStoreFactory.create { File(tmp.root, "s.preferences_pb") })
        assertFalse(repo.dynamicColor.first())
    }
}
