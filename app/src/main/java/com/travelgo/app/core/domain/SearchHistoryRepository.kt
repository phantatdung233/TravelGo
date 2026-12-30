package com.travelgo.app.core.domain

import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.SearchHistoryEntry
import kotlinx.coroutines.flow.Flow

interface SearchHistoryRepository {
    fun observeRecent(): Flow<List<SearchHistoryEntry>>
    suspend fun record(origin: PlacePoint, destination: PlacePoint)
    suspend fun delete(id: Long)
    suspend fun clearAll()
}
