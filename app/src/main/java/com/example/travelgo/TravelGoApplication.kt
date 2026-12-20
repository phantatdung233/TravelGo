package com.example.travelgo

import android.app.Application
import com.example.travelgo.data.local.TravelGoDatabase
import com.example.travelgo.data.local.favorites.RoomFavoritesRepository
import com.example.travelgo.data.source.asset.AssetDataRepository
import com.example.travelgo.domain.DataRepository
import com.example.travelgo.domain.FavoritesRepository

class TravelGoApplication : Application() {
    val dataRepository: DataRepository by lazy { AssetDataRepository(this) }
    val database: TravelGoDatabase by lazy { TravelGoDatabase.getInstance(this) }
    val favoritesRepository: FavoritesRepository by lazy {
        RoomFavoritesRepository(database.favoritePlaceDao())
    }
}
