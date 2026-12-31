package com.travelgo.app.core.database.entity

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
