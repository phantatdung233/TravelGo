package com.travelgo.app.core.location.di

import android.content.Context
import com.travelgo.app.core.domain.CurrentLocationProvider
import com.travelgo.app.core.location.AndroidCurrentLocationProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object LocationModule {
    @Provides
    @Singleton
    fun provideCurrentLocationProvider(
        @ApplicationContext context: Context
    ): CurrentLocationProvider = AndroidCurrentLocationProvider(context)
}
