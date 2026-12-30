package com.travelgo.app.feature.placesearch.di

import android.content.Context
import com.travelgo.app.core.database.dao.GeocodeCacheDao
import com.travelgo.app.core.di.ApplicationScope
import com.travelgo.app.core.domain.GeocodeRateLimiter
import com.travelgo.app.core.domain.GeocodingProvider
import com.travelgo.app.feature.placesearch.data.CachingGeocodingProvider
import com.travelgo.app.feature.placesearch.data.NominatimGeocodingProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object PlaceSearchModule {
    @Provides
    @Singleton
    fun provideGeocodeRateLimiter(): GeocodeRateLimiter = GeocodeRateLimiter()

    @Provides
    @Singleton
    fun provideNominatimGeocodingProvider(
        @ApplicationContext context: Context,
        rateLimiter: GeocodeRateLimiter
    ): NominatimGeocodingProvider {
        val versionName = try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
        } catch (_: Exception) {
            "1.0"
        }
        val userAgent = "TravelGo/$versionName (Android; github.com/phantatdung233/TravelGo)"
        return NominatimGeocodingProvider(
            rateLimiter = rateLimiter,
            userAgent = userAgent
        )
    }

    @Provides
    @Singleton
    fun provideGeocodingProvider(
        geocodeCacheDao: GeocodeCacheDao,
        remote: NominatimGeocodingProvider,
        @ApplicationScope appScope: CoroutineScope
    ): GeocodingProvider = CachingGeocodingProvider(
        cacheDao = geocodeCacheDao,
        remote = remote,
        cleanupScope = appScope
    )
}
