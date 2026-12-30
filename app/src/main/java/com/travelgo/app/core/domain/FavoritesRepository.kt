package com.travelgo.app.core.domain

import com.travelgo.app.core.model.FavoritePlace
import kotlinx.coroutines.flow.Flow

interface FavoritesRepository {
    fun observeAll(): Flow<List<FavoritePlace>>
    suspend fun getAll(): List<FavoritePlace>
    suspend fun getById(id: Long): FavoritePlace?
    suspend fun save(
        name: String,
        defaultName: String,
        label: String?,
        group: String?,
        lat: Double,
        lng: Double
    ): Long

    suspend fun update(place: FavoritePlace)
    suspend fun assignReservedLabel(placeId: Long, label: String?)
    suspend fun delete(id: Long)
}
