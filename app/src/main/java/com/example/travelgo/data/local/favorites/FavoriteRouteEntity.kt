package com.example.travelgo.data.local.favorites

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "favorite_routes")
data class FavoriteRouteEntity(
    @PrimaryKey
    val routeId: Int,
    val savedAt: Long
)
