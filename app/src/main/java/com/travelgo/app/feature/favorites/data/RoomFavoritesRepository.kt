package com.travelgo.app.feature.favorites.data

import com.travelgo.app.core.database.dao.FavoritePlaceDao
import com.travelgo.app.core.database.entity.FavoritePlaceEntity
import com.travelgo.app.core.database.entity.toDomain
import com.travelgo.app.core.database.entity.toEntity
import com.travelgo.app.core.domain.FavoritesRepository
import com.travelgo.app.core.model.FavoritePlace
import com.travelgo.app.core.model.normalizeFavoriteGroup
import com.travelgo.app.core.model.normalizeFavoriteLabel
import com.travelgo.app.core.model.resolveFavoriteName
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomFavoritesRepository(
    private val dao: FavoritePlaceDao,
    private val clock: () -> Long = { System.currentTimeMillis() }
) : FavoritesRepository {

    override fun observeAll(): Flow<List<FavoritePlace>> =
        dao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun getAll(): List<FavoritePlace> =
        dao.getAll().map { it.toDomain() }

    override suspend fun getById(id: Long): FavoritePlace? =
        dao.getById(id)?.toDomain()

    override suspend fun save(
        name: String,
        defaultName: String,
        label: String?,
        group: String?,
        lat: Double,
        lng: Double
    ): Long {
        val resolvedName = resolveFavoriteName(
            inputName = name,
            defaultName = defaultName,
            lat = lat,
            lng = lng
        )
        val entity = FavoritePlaceEntity(
            name = resolvedName,
            label = normalizeFavoriteLabel(label),
            group = normalizeFavoriteGroup(group),
            lat = lat,
            lng = lng,
            createdAt = clock()
        )
        return dao.insertWithReservedLabel(entity)
    }

    override suspend fun update(place: FavoritePlace) {
        val entity = place.copy(
            name = resolveFavoriteName(
                inputName = place.name,
                defaultName = place.name,
                lat = place.lat,
                lng = place.lng
            ),
            label = normalizeFavoriteLabel(place.label),
            group = normalizeFavoriteGroup(place.group)
        ).toEntity()
        dao.updateWithReservedLabel(entity)
    }

    override suspend fun assignReservedLabel(placeId: Long, label: String?) {
        dao.assignReservedLabel(placeId, label)
    }

    override suspend fun delete(id: Long) {
        dao.deleteById(id)
    }
}
