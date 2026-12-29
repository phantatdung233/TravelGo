package com.example.travelgo.data.local.history

import com.example.travelgo.domain.MAX_SEARCH_HISTORY_ENTRIES
import com.example.travelgo.domain.PlacePoint
import com.example.travelgo.domain.SearchHistoryEntry
import com.example.travelgo.domain.SearchHistoryRepository
import com.example.travelgo.domain.buildSearchHistoryPairKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomSearchHistoryRepository(
    private val dao: SearchHistoryDao,
    private val maxEntries: Int = MAX_SEARCH_HISTORY_ENTRIES,
    private val clock: () -> Long = { System.currentTimeMillis() }
) : SearchHistoryRepository {
    override fun observeRecent(): Flow<List<SearchHistoryEntry>> =
        dao.observeRecent(maxEntries).map { list -> list.map { it.toDomain() } }

    override suspend fun record(origin: PlacePoint, destination: PlacePoint) {
        val entity = SearchHistoryEntity(
            pairKey = buildSearchHistoryPairKey(origin, destination),
            originName = origin.name,
            originLat = origin.lat,
            originLng = origin.lng,
            destinationName = destination.name,
            destinationLat = destination.lat,
            destinationLng = destination.lng,
            searchedAtMillis = clock()
        )
        dao.recordEntry(entity, maxEntries)
    }

    override suspend fun delete(id: Long) {
        dao.deleteById(id)
    }

    override suspend fun clearAll() {
        dao.clearAll()
    }
}
