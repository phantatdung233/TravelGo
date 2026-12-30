package com.travelgo.app.feature.settings.data

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.travelgo.app.core.model.ThemeMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PreferencesThemeRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun themePreferenceRepositoryDefaultsToSystemAndPersistsSelectionAndCache() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File(tempFolder.root, "theme.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { file }
        )
        val repo = PreferencesThemeRepository(dataStore, cacheContext = context)

        assertEquals(ThemeMode.SYSTEM, repo.readCachedThemeMode())
        assertEquals(ThemeMode.SYSTEM, repo.observeThemeMode().first())

        repo.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, repo.readCachedThemeMode())
        assertEquals(ThemeMode.DARK, repo.observeThemeMode().first())

        repo.setThemeMode(ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, repo.readCachedThemeMode())
        assertEquals(ThemeMode.LIGHT, repo.observeThemeMode().first())
    }
}
