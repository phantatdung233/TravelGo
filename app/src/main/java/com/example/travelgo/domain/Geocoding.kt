package com.example.travelgo.domain

import com.example.travelgo.domain.model.LatLng
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.roundToInt

const val GEOCODE_MIN_QUERY_LENGTH: Int = 3
const val GEOCODE_MAX_RESULTS: Int = 5
const val GEOCODE_CACHE_TTL_MILLIS: Long = 7L * 24L * 60L * 60L * 1000L
const val GEOCODE_RATE_LIMIT_MILLIS: Long = 1_000L
const val HCMC_SERVICE_RADIUS_METERS: Double = 25_000.0
val HCMC_CENTER: LatLng = LatLng(10.7769, 106.7009)
const val HCMC_VIEWBOX: String = "106.35,11.16,107.02,10.35"

data class GeocodePlace(
    val shortName: String,
    val fullAddress: String,
    val secondaryAddress: String,
    val location: LatLng,
    val type: String,
    val outOfServiceArea: Boolean
) {
    fun toPlacePoint(): PlacePoint = PlacePoint(
        name = shortName.ifBlank { fullAddress },
        lat = location.latitude,
        lng = location.longitude,
        source = PlaceSource.Address
    )
}

enum class GeocodeErrorKind {
    Network,
    Server,
    Timeout
}

sealed interface GeocodeResult {
    data class Ok(
        val items: List<GeocodePlace>,
        val fromCache: Boolean = false
    ) : GeocodeResult

    data object Empty : GeocodeResult
    data class Error(val kind: GeocodeErrorKind) : GeocodeResult
}

interface GeocodingProvider {
    suspend fun search(query: String, near: LatLng?): GeocodeResult
}

fun isValidLatLng(point: LatLng): Boolean =
    point.latitude.isFinite() &&
        point.longitude.isFinite() &&
        point.latitude in -90.0..90.0 &&
        point.longitude in -180.0..180.0

fun isWithinHcmcServiceArea(
    point: LatLng,
    center: LatLng = HCMC_CENTER,
    radiusMeters: Double = HCMC_SERVICE_RADIUS_METERS
): Boolean = isValidLatLng(point) && haversineMeters(center, point) <= radiusMeters

fun splitDisplayName(displayName: String): Pair<String, String> {
    val parts = displayName.split(',')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    if (parts.isEmpty()) return "" to ""
    val shortName = parts.first()
    val secondary = if (parts.size > 1) parts.drop(1).joinToString(", ") else ""
    return shortName to secondary
}

fun buildGeocodeCacheKey(query: String, near: LatLng?): String {
    val normalized = normalizeQuery(query)
    val nearBucket = near?.let {
        "${(it.latitude * 100.0).roundToInt()},${(it.longitude * 100.0).roundToInt()}"
    } ?: "none"
    return "$normalized|$nearBucket"
}

fun isGeocodeCacheExpired(
    retrievedAtMillis: Long,
    nowMillis: Long,
    ttlMillis: Long = GEOCODE_CACHE_TTL_MILLIS
): Boolean {
    val age = nowMillis - retrievedAtMillis
    return age < 0L || age > ttlMillis
}

/**
 * Bộ giới hạn tần suất `1 yêu cầu/giây` dùng chung toàn ứng dụng theo `ADR-0006`.
 */
class GeocodeRateLimiter(
    private val minIntervalMillis: Long = GEOCODE_RATE_LIMIT_MILLIS,
    private val clockMillis: () -> Long = { System.nanoTime() / 1_000_000L },
    private val sleeper: suspend (Long) -> Unit = { delay(it) }
) {
    private val mutex = Mutex()
    private var lastRequestAtMillis: Long = Long.MIN_VALUE

    suspend fun acquire() {
        mutex.withLock {
            if (lastRequestAtMillis != Long.MIN_VALUE) {
                while (true) {
                    val before = clockMillis()
                    val waitMs = minIntervalMillis - (before - lastRequestAtMillis)
                    if (waitMs <= 0L) break
                    sleeper(waitMs)
                    if (clockMillis() <= before) break
                }
            }
            lastRequestAtMillis = clockMillis()
        }
    }
}
