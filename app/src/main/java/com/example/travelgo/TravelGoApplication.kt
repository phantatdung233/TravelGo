package com.example.travelgo

import android.app.Application
import com.example.travelgo.data.local.TravelGoDatabase
import com.example.travelgo.data.local.favorites.RoomFavoritesRepository
import com.example.travelgo.data.remote.walk.RemoteWalkRouteProvider
import com.example.travelgo.data.source.asset.AssetDataRepository
import com.example.travelgo.data.walk.CachingWalkRouteProvider
import com.example.travelgo.domain.DataRepository
import com.example.travelgo.domain.FavoritesRepository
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
    val walkRouteProvider: WalkRouteProvider by lazy {
        CachingWalkRouteProvider(
            cacheDao = database.walkRouteCacheDao(),
            remote = RemoteWalkRouteProvider(),
            cleanupScope = appScope
        )
    }
}
