package com.travelgo.app.feature.placesearch.data

import com.travelgo.app.core.database.dao.GeocodeCacheDao
import com.travelgo.app.core.database.entity.GeocodeCacheEntity
import com.travelgo.app.core.domain.GeocodingProvider
import com.travelgo.app.core.model.GEOCODE_CACHE_TTL_MILLIS
import com.travelgo.app.core.model.GeocodePlace
import com.travelgo.app.core.model.GeocodeResult
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.buildGeocodeCacheKey
import com.travelgo.app.core.model.isGeocodeCacheExpired
import com.travelgo.app.core.model.isWithinHcmcServiceArea
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

@Serializable
private data class CachedGeocodePlaceDto(
    val shortName: String,
    val fullAddress: String,
    val secondaryAddress: String,
    val lat: Double,
    val lng: Double,
    val type: String,
    val outOfServiceArea: Boolean
) {
    fun toDomain(): GeocodePlace = GeocodePlace(
        shortName = shortName,
        fullAddress = fullAddress,
        secondaryAddress = secondaryAddress,
        location = LatLng(lat, lng),
        type = type,
        outOfServiceArea = outOfServiceArea
    )

    companion object {
        fun fromDomain(place: GeocodePlace): CachedGeocodePlaceDto = CachedGeocodePlaceDto(
            shortName = place.shortName,
            fullAddress = place.fullAddress,
            secondaryAddress = place.secondaryAddress,
            lat = place.location.latitude,
            lng = place.location.longitude,
            type = place.type,
            outOfServiceArea = place.outOfServiceArea
        )
    }
}

/**
 * Lưu đệm kết quả tìm địa chỉ trong 7 ngày theo khoá `(normalizedQuery, nearRound1km)`.
 * Không lưu kết quả `Empty` hoặc `Error`.
 */
class CachingGeocodingProvider(
    private val cacheDao: GeocodeCacheDao,
    private val remote: GeocodingProvider,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val ttlMillis: Long = GEOCODE_CACHE_TTL_MILLIS,
    private val cleanupScope: CoroutineScope? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : GeocodingProvider {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun search(query: String, near: LatLng?): GeocodeResult {
        val now = clock()
        val cacheKey = buildGeocodeCacheKey(query, near)

        val cached = withContext(ioDispatcher) {
            cacheDao.findByKey(cacheKey)
        }
        if (cached != null && !isGeocodeCacheExpired(cached.retrievedAt, now, ttlMillis)) {
            val decoded = decodeItems(cached.payloadJson)
            if (decoded.isNotEmpty()) {
                return GeocodeResult.Ok(items = decoded, fromCache = true)
            }
        }

        scheduleExpiredCleanup(now - ttlMillis)

        return when (val remoteResult = remote.search(query, near)) {
            is GeocodeResult.Ok -> {
                val inArea = remoteResult.items.filter {
                    !it.outOfServiceArea && isWithinHcmcServiceArea(it.location)
                }
                if (inArea.isEmpty()) {
                    GeocodeResult.Empty
                } else {
                    val encoded = json.encodeToString(
                        inArea.map(CachedGeocodePlaceDto::fromDomain)
                    )
                    val savedAt = clock()
                    withContext(ioDispatcher) {
                        cacheDao.upsert(
                            GeocodeCacheEntity(
                                cacheKey = cacheKey,
                                queryText = query.trim(),
                                payloadJson = encoded,
                                retrievedAt = savedAt
                            )
                        )
                    }
                    remoteResult.copy(items = inArea, fromCache = false)
                }
            }
            GeocodeResult.Empty, is GeocodeResult.Error -> remoteResult
        }
    }

    private fun decodeItems(payloadJson: String): List<GeocodePlace> = try {
        json.decodeFromString<List<CachedGeocodePlaceDto>>(payloadJson)
            .map(CachedGeocodePlaceDto::toDomain)
            .filter { !it.outOfServiceArea && isWithinHcmcServiceArea(it.location) }
    } catch (_: SerializationException) {
        emptyList()
    } catch (_: IllegalArgumentException) {
        emptyList()
    }

    private suspend fun scheduleExpiredCleanup(minRetrievedAt: Long) {
        val cleanup: suspend () -> Unit = {
            try {
                withContext(ioDispatcher) {
                    cacheDao.deleteExpired(minRetrievedAt)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Dọn nền lỗi không làm hỏng luồng tra cứu địa chỉ.
            }
        }
        if (cleanupScope != null) {
            cleanupScope.launch { cleanup() }
        } else {
            cleanup()
        }
    }
}
