package com.example.travelgo

import android.app.Application
import com.example.travelgo.data.source.asset.AssetDataRepository
import com.example.travelgo.domain.DataRepository

class TravelGoApplication : Application() {
    val dataRepository: DataRepository by lazy { AssetDataRepository(this) }
}
