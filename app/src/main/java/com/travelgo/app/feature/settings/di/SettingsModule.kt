package com.travelgo.app.feature.settings.di

import android.content.Context
import com.travelgo.app.core.domain.ThemePreferenceRepository
import com.travelgo.app.feature.settings.data.PreferencesThemeRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object SettingsModule {
    @Provides
    @Singleton
    fun provideThemePreferenceRepository(
        @ApplicationContext context: Context
    ): ThemePreferenceRepository = PreferencesThemeRepository(context)
}
