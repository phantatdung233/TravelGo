package com.travelgo.app.feature.favorites.data

import com.travelgo.app.core.database.dao.FavoriteRouteDao
import com.travelgo.app.core.domain.FavoriteRoutesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomFavoriteRoutesRepository(
    private val dao: FavoriteRouteDao,
    private val clock: () -> Long = { System.currentTimeMillis() }
) : FavoriteRoutesRepository {
    override fun observeSavedRouteIds(): Flow<Set<Int>> =
        dao.observeSavedRouteIds().map { it.toSet() }

    override suspend fun toggle(routeId: Int): Boolean =
        dao.toggle(routeId = routeId, savedAt = clock())

    override suspend fun isSaved(routeId: Int): Boolean =
        dao.isSaved(routeId)
}
