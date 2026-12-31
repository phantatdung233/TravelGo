package com.travelgo.app.core.domain

import kotlinx.coroutines.flow.Flow

interface FavoriteStopsRepository {
    fun observeSavedStopIds(): Flow<Set<Int>>
    suspend fun toggle(stationId: Int): Boolean
    suspend fun isSaved(stationId: Int): Boolean
}
