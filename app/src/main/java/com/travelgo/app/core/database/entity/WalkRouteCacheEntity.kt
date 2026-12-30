package com.travelgo.app.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "walk_route_cache",
    indices = [
        Index(value = ["fromLat4", "fromLng4", "toLat4", "toLng4"])
    ]
)
data class WalkRouteCacheEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val fromLat4: Long,
    val fromLng4: Long,
    val toLat4: Long,
    val toLng4: Long,
    val fromLat: Double,
    val fromLng: Double,
    val toLat: Double,
    val toLng: Double,
    val geometry: String,
    val distanceMeters: Double,
    val durationSeconds: Int,
    val service: String,
    val retrievedAt: Long
)
