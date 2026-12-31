package com.travelgo.app.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "favorite_stops")
data class FavoriteStopEntity(
    @PrimaryKey
    val stationId: Int,
    val savedAt: Long
)
