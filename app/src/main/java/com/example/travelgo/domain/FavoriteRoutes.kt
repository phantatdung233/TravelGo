package com.example.travelgo.domain

import kotlinx.coroutines.flow.Flow

interface FavoriteRoutesRepository {
    fun observeSavedRouteIds(): Flow<Set<Int>>
    suspend fun toggle(routeId: Int): Boolean
    suspend fun isSaved(routeId: Int): Boolean
}
