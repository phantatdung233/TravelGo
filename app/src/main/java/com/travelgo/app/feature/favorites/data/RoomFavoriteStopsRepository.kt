package com.travelgo.app.feature.favorites.data

import com.travelgo.app.core.database.dao.FavoriteStopDao
import com.travelgo.app.core.domain.FavoriteStopsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomFavoriteStopsRepository(
    private val dao: FavoriteStopDao,
    private val clock: () -> Long = { System.currentTimeMillis() }
) : FavoriteStopsRepository {
    override fun observeSavedStopIds(): Flow<Set<Int>> =
        dao.observeSavedStopIds().map { LinkedHashSet(it) }

    override suspend fun toggle(stationId: Int): Boolean =
        dao.toggle(stationId = stationId, savedAt = clock())

    override suspend fun isSaved(stationId: Int): Boolean =
        dao.isSaved(stationId)
}
