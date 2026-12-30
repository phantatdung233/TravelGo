package com.travelgo.app.feature.journey.data

import com.travelgo.app.core.database.dao.WalkRouteCacheDao
import com.travelgo.app.core.database.entity.WalkRouteCacheEntity
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.feature.journey.domain.WALK_CACHE_MATCH_METERS
import com.travelgo.app.feature.journey.domain.WALK_CACHE_TTL_MILLIS
import com.travelgo.app.feature.journey.domain.WalkResult
import com.travelgo.app.feature.journey.domain.WalkRouteProvider
import com.travelgo.app.feature.journey.domain.WalkSource
import com.travelgo.app.feature.journey.domain.decodePolyline6
import com.travelgo.app.feature.journey.domain.encodePolyline6
import com.travelgo.app.feature.journey.domain.isSameWalkPoint
import com.travelgo.app.feature.journey.domain.isWalkCacheExpired
import com.travelgo.app.feature.journey.domain.isWithinWalkCacheTolerance
import com.travelgo.app.feature.journey.domain.roundCoord4Key
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max

/**
 * Triển khai cache-aside theo `ADR-0002`:
 * - Khoảng cách `< 1 m`: trả ngay `0 m / 0 s`, không gọi mạng hay DB.
 * - Tra cache theo bộ khoá làm tròn 4 chữ số (±1 ô để không trượt qua ranh làm tròn), lọc haversine `≤ 8 m`
 *   ở cả hai đầu mút và còn hạn 30 ngày, ưu tiên bản mới nhất.
 * - Cache miss: dọn nền bản ghi quá hạn rồi gọi mạng; chỉ lưu Room khi có kết quả `Ok` với hình dạng khác rỗng.
 */
class CachingWalkRouteProvider(
    private val cacheDao: WalkRouteCacheDao,
    private val remote: WalkRouteProvider,
    private val serviceName: String = RemoteWalkRouteProvider.SERVICE_NAME,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val ttlMillis: Long = WALK_CACHE_TTL_MILLIS,
    private val matchMeters: Double = WALK_CACHE_MATCH_METERS,
    private val cleanupScope: CoroutineScope? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : WalkRouteProvider {

    override suspend fun route(from: LatLng, to: LatLng): WalkResult {
        val now = clock()
        if (isSameWalkPoint(from, to)) {
            return WalkResult.Ok(
                geometry = listOf(from),
                distanceMeters = 0.0,
                durationSeconds = 0,
                source = WalkSource.Cache,
                retrievedAt = now
            )
        }

        val cached = findValidCachedRoute(from, to, now)
        if (cached != null) {
            return cached
        }

        scheduleExpiredCleanup(now - ttlMillis)

        return when (val remoteResult = remote.route(from, to)) {
            is WalkResult.Ok -> {
                val retrievedAt = remoteResult.retrievedAt
                val entity = WalkRouteCacheEntity(
                    fromLat4 = roundCoord4Key(from.latitude),
                    fromLng4 = roundCoord4Key(from.longitude),
                    toLat4 = roundCoord4Key(to.latitude),
                    toLng4 = roundCoord4Key(to.longitude),
                    fromLat = from.latitude,
                    fromLng = from.longitude,
                    toLat = to.latitude,
                    toLng = to.longitude,
                    geometry = encodePolyline6(remoteResult.geometry),
                    distanceMeters = remoteResult.distanceMeters,
                    durationSeconds = remoteResult.durationSeconds,
                    service = serviceName,
                    retrievedAt = retrievedAt
                )
                withContext(ioDispatcher) {
                    cacheDao.insert(entity)
                }
                remoteResult.copy(source = WalkSource.Network)
            }
            is WalkResult.Error -> remoteResult
        }
    }

    private suspend fun findValidCachedRoute(
        from: LatLng,
        to: LatLng,
        now: Long
    ): WalkResult.Ok? = withContext(ioDispatcher) {
        val fromLatKey = roundCoord4Key(from.latitude)
        val fromLngKey = roundCoord4Key(from.longitude)
        val toLatKey = roundCoord4Key(to.latitude)
        val toLngKey = roundCoord4Key(to.longitude)
        val latDelta = max(1L, ceil(matchMeters / METERS_PER_LAT_BUCKET).toLong())
        val fromLngDelta = lngBucketDelta(from.latitude)
        val toLngDelta = lngBucketDelta(to.latitude)
        val minRetrievedAt = now - ttlMillis

        val candidates = cacheDao.findCandidates(
            fromLatMin = fromLatKey - latDelta,
            fromLatMax = fromLatKey + latDelta,
            fromLngMin = fromLngKey - fromLngDelta,
            fromLngMax = fromLngKey + fromLngDelta,
            toLatMin = toLatKey - latDelta,
            toLatMax = toLatKey + latDelta,
            toLngMin = toLngKey - toLngDelta,
            toLngMax = toLngKey + toLngDelta,
            minRetrievedAt = minRetrievedAt
        )

        candidates
            .asSequence()
            .filter { !isWalkCacheExpired(it.retrievedAt, now, ttlMillis) }
            .filter {
                isWithinWalkCacheTolerance(
                    queryFrom = from,
                    queryTo = to,
                    cachedFrom = LatLng(it.fromLat, it.fromLng),
                    cachedTo = LatLng(it.toLat, it.toLng),
                    maxMeters = matchMeters
                )
            }
            .mapNotNull { entry ->
                val points = decodePolyline6(entry.geometry)
                if (points.isEmpty()) null
                else WalkResult.Ok(
                    geometry = points,
                    distanceMeters = entry.distanceMeters,
                    durationSeconds = entry.durationSeconds,
                    source = WalkSource.Cache,
                    retrievedAt = entry.retrievedAt
                )
            }
            .firstOrNull()
    }

    private fun lngBucketDelta(latitude: Double): Long {
        val cosLat = abs(cos(Math.toRadians(latitude))).coerceAtLeast(0.01)
        val metersPerBucket = METERS_PER_LAT_BUCKET * cosLat
        return max(1L, ceil(matchMeters / metersPerBucket).toLong())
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
                // Dọn nền lỗi không được làm hỏng luồng tra cứu chính
            }
        }
        if (cleanupScope != null) {
            cleanupScope.launch { cleanup() }
        } else {
            cleanup()
        }
    }

    companion object {
        // 0.0001° vĩ độ ≈ 11.132 m
        private const val METERS_PER_LAT_BUCKET = 11.132
    }
}
