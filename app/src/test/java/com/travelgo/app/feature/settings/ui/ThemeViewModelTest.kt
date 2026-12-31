package com.travelgo.app.feature.settings.ui

import android.app.Application
import android.os.Looper
import com.travelgo.app.core.domain.ThemePreferenceRepository
import com.travelgo.app.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ThemeViewModelTest {

    private class FakeThemePreferenceRepository(
        initial: ThemeMode = ThemeMode.SYSTEM
    ) : ThemePreferenceRepository {
        private val flow = MutableStateFlow(initial)
        override fun readCachedThemeMode(): ThemeMode = flow.value
        override fun observeThemeMode(): Flow<ThemeMode> = flow
        override suspend fun setThemeMode(mode: ThemeMode) {
            flow.value = mode
        }
    }

    @Test
    fun initializesFromCachedThemeModeAndUpdatesOnSetThemeMode() {
        val repo = FakeThemePreferenceRepository(initial = ThemeMode.LIGHT)
        val model = ThemeViewModel(repo)
        assertEquals(ThemeMode.LIGHT, model.themeMode.value)

        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(ThemeMode.LIGHT, model.themeMode.value)

        model.setThemeMode(ThemeMode.DARK)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(ThemeMode.DARK, model.themeMode.value)

        model.setThemeMode(ThemeMode.SYSTEM)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(ThemeMode.SYSTEM, model.themeMode.value)
    }
}
