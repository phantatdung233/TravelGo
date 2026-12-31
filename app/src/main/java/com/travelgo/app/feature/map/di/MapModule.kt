package com.travelgo.app.feature.map.di

import android.content.Context
import com.travelgo.app.feature.map.data.PreferencesStationPreferencesStore
import com.travelgo.app.feature.map.domain.StationPreferencesStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object MapModule {
    @Provides
    @Singleton
    fun provideStationPreferencesStore(
        @ApplicationContext context: Context
    ): StationPreferencesStore = PreferencesStationPreferencesStore(context)
}
