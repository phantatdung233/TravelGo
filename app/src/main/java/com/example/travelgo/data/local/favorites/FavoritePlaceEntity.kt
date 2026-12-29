package com.example.travelgo.data.local.favorites

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.travelgo.domain.FavoritePlace
import com.example.travelgo.domain.normalizeFavoriteLabel

@Entity(tableName = "favorite_places")
data class FavoritePlaceEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val label: String?,
    @ColumnInfo(name = "place_group")
    val group: String?,
    val lat: Double,
    val lng: Double,
    val createdAt: Long
)

fun FavoritePlaceEntity.toDomain(): FavoritePlace = FavoritePlace(
    id = id,
    name = name,
    label = normalizeFavoriteLabel(label),
    group = group,
    lat = lat,
    lng = lng,
    createdAt = createdAt
)

fun FavoritePlace.toEntity(): FavoritePlaceEntity = FavoritePlaceEntity(
    id = id,
    name = name,
    label = label,
    group = group,
    lat = lat,
    lng = lng,
    createdAt = createdAt
)
