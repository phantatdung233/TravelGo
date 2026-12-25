package com.example.travelgo

import android.app.Application
import com.example.travelgo.data.geocode.CachingGeocodingProvider
import com.example.travelgo.data.location.AndroidCurrentLocationProvider
import com.example.travelgo.data.local.TravelGoDatabase
import com.example.travelgo.data.local.favorites.RoomFavoritesRepository
import com.example.travelgo.data.remote.geocode.NominatimGeocodingProvider
import com.example.travelgo.data.remote.walk.RemoteWalkRouteProvider
import com.example.travelgo.data.source.asset.AssetDataRepository
import com.example.travelgo.data.walk.CachingWalkRouteProvider
import com.example.travelgo.domain.CurrentLocationProvider
import com.example.travelgo.domain.DataRepository
import com.example.travelgo.domain.FavoritesRepository
import com.example.travelgo.domain.GeocodeRateLimiter
import com.example.travelgo.domain.GeocodingProvider
import com.example.travelgo.domain.WalkRouteProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class TravelGoApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val dataRepository: DataRepository by lazy { AssetDataRepository(this) }
    val database: TravelGoDatabase by lazy { TravelGoDatabase.getInstance(this) }
    val favoritesRepository: FavoritesRepository by lazy {
        RoomFavoritesRepository(database.favoritePlaceDao())
    }
    val currentLocationProvider: CurrentLocationProvider by lazy {
        AndroidCurrentLocationProvider(this)
    }
    val geocodeRateLimiter: GeocodeRateLimiter by lazy { GeocodeRateLimiter() }
    val geocodingProvider: GeocodingProvider by lazy {
        val versionName = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0"
        } catch (_: Exception) {
            "1.0"
        }
        val userAgent = "TravelGo/$versionName (Android; github.com/phantatdung233/TravelGo)"
        CachingGeocodingProvider(
            cacheDao = database.geocodeCacheDao(),
            remote = NominatimGeocodingProvider(
                rateLimiter = geocodeRateLimiter,
                userAgent = userAgent
            ),
            cleanupScope = appScope
        )
    }
    val walkRouteProvider: WalkRouteProvider by lazy {
        CachingWalkRouteProvider(
            cacheDao = database.walkRouteCacheDao(),
            remote = RemoteWalkRouteProvider(),
            cleanupScope = appScope
        )
    }
}
