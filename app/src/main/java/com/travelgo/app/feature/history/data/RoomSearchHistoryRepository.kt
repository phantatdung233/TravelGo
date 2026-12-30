package com.travelgo.app.feature.history.data

import com.travelgo.app.core.database.dao.SearchHistoryDao
import com.travelgo.app.core.database.entity.SearchHistoryEntity
import com.travelgo.app.core.database.entity.toDomain
import com.travelgo.app.core.domain.SearchHistoryRepository
import com.travelgo.app.core.model.MAX_SEARCH_HISTORY_ENTRIES
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.SearchHistoryEntry
import com.travelgo.app.core.model.buildSearchHistoryPairKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class RoomSearchHistoryRepository(
    private val dao: SearchHistoryDao,
    private val maxEntries: Int,
    private val clock: () -> Long
) : SearchHistoryRepository {

    @Inject
    constructor(dao: SearchHistoryDao) : this(
        dao = dao,
        maxEntries = MAX_SEARCH_HISTORY_ENTRIES,
        clock = { System.currentTimeMillis() }
    )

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
