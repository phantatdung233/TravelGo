package com.example.travelgo

import android.app.Application
import com.example.travelgo.data.geocode.CachingGeocodingProvider
import com.example.travelgo.data.location.AndroidCurrentLocationProvider
import com.example.travelgo.data.local.TravelGoDatabase
import com.example.travelgo.data.local.favorites.RoomFavoriteRoutesRepository
import com.example.travelgo.data.local.favorites.RoomFavoritesRepository
import com.example.travelgo.data.local.history.RoomSearchHistoryRepository
import com.example.travelgo.data.preferences.PreferencesThemeRepository
import com.example.travelgo.data.remote.geocode.NominatimGeocodingProvider
import com.example.travelgo.data.remote.update.FirebaseDataUpdateRemoteSource
import com.example.travelgo.data.remote.walk.RemoteWalkRouteProvider
import com.example.travelgo.data.source.BaselineDataRepository
import com.example.travelgo.data.update.BaselineDataUpdater
import com.example.travelgo.data.update.DataUpdateStateStore
import com.example.travelgo.data.update.PreferencesDataUpdateStateStore
import com.example.travelgo.data.walk.CachingWalkRouteProvider
import com.example.travelgo.domain.CurrentLocationProvider
import com.example.travelgo.domain.DataRepository
import com.example.travelgo.domain.DataUpdater
import com.example.travelgo.domain.FavoriteRoutesRepository
import com.example.travelgo.domain.FavoritesRepository
import com.example.travelgo.domain.GeocodeRateLimiter
import com.example.travelgo.domain.GeocodingProvider
import com.example.travelgo.domain.SearchHistoryRepository
import com.example.travelgo.domain.ThemePreferenceRepository
import com.example.travelgo.domain.WalkRouteProvider
import com.example.travelgo.ui.components.ensureOsmdroidConfigured
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

class TravelGoApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ensureOsmdroidConfigured(this)
    }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val autoUpdateStarted = AtomicBoolean(false)

    val dataUpdateStateStore: DataUpdateStateStore by lazy {
        PreferencesDataUpdateStateStore(this)
    }
    val baselineDataRepository: BaselineDataRepository by lazy {
        BaselineDataRepository(this, dataUpdateStateStore)
    }
    val dataRepository: DataRepository get() = baselineDataRepository
    val dataUpdater: DataUpdater by lazy {
        BaselineDataUpdater(
            repository = baselineDataRepository,
            remoteSource = FirebaseDataUpdateRemoteSource(this),
            stateStore = dataUpdateStateStore
        )
    }
    val database: TravelGoDatabase by lazy { TravelGoDatabase.getInstance(this) }
    val favoritesRepository: FavoritesRepository by lazy {
        RoomFavoritesRepository(database.favoritePlaceDao())
    }
    val favoriteRoutesRepository: FavoriteRoutesRepository by lazy {
        RoomFavoriteRoutesRepository(database.favoriteRouteDao())
    }
    val searchHistoryRepository: SearchHistoryRepository by lazy {
        RoomSearchHistoryRepository(database.searchHistoryDao())
    }
    val themePreferenceRepository: ThemePreferenceRepository by lazy {
        PreferencesThemeRepository(this)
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

    fun triggerBackgroundDataUpdateCheck() {
        if (autoUpdateStarted.compareAndSet(false, true)) {
            appScope.launch {
                dataUpdater.checkAndApply(manual = false)
            }
        }
    }
}
