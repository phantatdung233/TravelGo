package com.travelgo.app.feature.journey.di

import com.travelgo.app.core.di.ApplicationScope
import com.travelgo.app.core.database.dao.WalkRouteCacheDao
import com.travelgo.app.feature.journey.data.CachingWalkRouteProvider
import com.travelgo.app.feature.journey.data.FallbackWalkRouteProvider
import com.travelgo.app.feature.journey.data.OsrmFootWalkRouteProvider
import com.travelgo.app.feature.journey.data.RemoteWalkRouteProvider
import com.travelgo.app.feature.journey.domain.WalkRouteProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object JourneyModule {
    @Provides
    @Singleton
    fun provideOsrmFootWalkRouteProvider(): OsrmFootWalkRouteProvider = OsrmFootWalkRouteProvider()

    @Provides
    @Singleton
    fun provideRemoteWalkRouteProvider(): RemoteWalkRouteProvider = RemoteWalkRouteProvider()

    @Provides
    @Singleton
    fun provideWalkRouteProvider(
        walkRouteCacheDao: WalkRouteCacheDao,
        primary: OsrmFootWalkRouteProvider,
        secondary: RemoteWalkRouteProvider,
        @ApplicationScope appScope: CoroutineScope
    ): WalkRouteProvider = CachingWalkRouteProvider(
        cacheDao = walkRouteCacheDao,
        remote = FallbackWalkRouteProvider(
            primary = primary,
            secondary = secondary
        ),
        serviceName = OsrmFootWalkRouteProvider.SERVICE_NAME,
        cleanupScope = appScope
    )
}
