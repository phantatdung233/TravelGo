package com.example.travelgo.data.local.geocode

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "geocode_cache")
data class GeocodeCacheEntity(
    @PrimaryKey
    val cacheKey: String,
    val queryText: String,
    val payloadJson: String,
    val retrievedAt: Long
)
