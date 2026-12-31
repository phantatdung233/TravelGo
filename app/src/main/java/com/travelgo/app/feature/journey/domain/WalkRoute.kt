package com.travelgo.app.feature.journey.domain

import com.travelgo.app.core.domain.haversineMeters
import com.travelgo.app.core.model.LatLng
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlin.math.roundToLong

const val WALK_CACHE_TTL_MILLIS: Long = 30L * 24L * 60L * 60L * 1000L
const val WALK_CACHE_MATCH_METERS: Double = 8.0
const val WALK_SAME_POINT_METERS: Double = 1.0
const val WALK_WARM_DEFAULT_LIMIT: Int = 10
private const val COORD_SCALE_4: Long = 10_000L

enum class WalkSource {
    Network,
    Cache
}

enum class WalkErrorKind {
    Network,
    Server,
    NoRoute,
    Timeout
}

sealed interface WalkResult {
    data class Ok(
        val geometry: List<LatLng>,
        val distanceMeters: Double,
        val durationSeconds: Int,
        val source: WalkSource,
        val retrievedAt: Long
    ) : WalkResult {
        init {
            require(geometry.isNotEmpty()) { "WalkResult.Ok must have non-empty geometry" }
            require(distanceMeters.isFinite() && distanceMeters >= 0.0) {
                "distanceMeters must be finite and non-negative"
            }
            require(durationSeconds >= 0) { "durationSeconds must be non-negative" }
        }
    }

    data class Error(val kind: WalkErrorKind) : WalkResult
}

data class WarmFailure(
    val from: LatLng,
    val to: LatLng,
    val error: WalkErrorKind
)

data class WarmReport(
    val succeeded: Int,
    val failed: List<WarmFailure>
)

interface WalkRouteProvider {
    suspend fun route(from: LatLng, to: LatLng): WalkResult

    suspend fun warm(
        origin: LatLng,
        stops: List<LatLng>,
        limit: Int = WALK_WARM_DEFAULT_LIMIT
    ): WarmReport = warmWalkRoutes(this, origin, stops, limit)
}

/**
 * Làm tròn toạ độ tới 4 chữ số thập phân (dưới dạng số nguyên nhân `10_000`)
 * để làm khoá chỉ mục SQLite chính xác, tránh sai số dấu phẩy động.
 */
fun roundCoord4Key(value: Double): Long = (value * COORD_SCALE_4).roundToLong()

fun roundCoord4(value: Double): Double = roundCoord4Key(value).toDouble() / COORD_SCALE_4

fun isSameWalkPoint(from: LatLng, to: LatLng): Boolean =
    haversineMeters(from, to) < WALK_SAME_POINT_METERS

fun isWithinWalkCacheTolerance(
    queryFrom: LatLng,
    queryTo: LatLng,
    cachedFrom: LatLng,
    cachedTo: LatLng,
    maxMeters: Double = WALK_CACHE_MATCH_METERS
): Boolean = haversineMeters(queryFrom, cachedFrom) <= maxMeters &&
    haversineMeters(queryTo, cachedTo) <= maxMeters

fun isWalkCacheExpired(
    retrievedAt: Long,
    nowMillis: Long,
    ttlMillis: Long = WALK_CACHE_TTL_MILLIS
): Boolean = nowMillis - retrievedAt > ttlMillis

/**
 * Làm ấm cache song song cho các cặp `(origin, stop)` với tối đa `limit` yêu cầu đồng thời.
 * Lưu các cặp thành công qua `provider.route(...)`, gom lỗi vào [WarmReport.failed] và không ném ngoại lệ
 * (ngoài [CancellationException] để giữ đúng cooperative cancellation của coroutines).
 */
suspend fun warmWalkRoutes(
    provider: WalkRouteProvider,
    origin: LatLng,
    stops: List<LatLng>,
    limit: Int = WALK_WARM_DEFAULT_LIMIT
): WarmReport {
    if (stops.isEmpty()) return WarmReport(succeeded = 0, failed = emptyList())
    val maxConcurrency = limit.coerceIn(1, WALK_WARM_DEFAULT_LIMIT)
    val semaphore = Semaphore(maxConcurrency)

    val outcomes = coroutineScope {
        stops.map { stop ->
            async {
                semaphore.withPermit {
                    try {
                        provider.route(origin, stop) to stop
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        WalkResult.Error(WalkErrorKind.Network) to stop
                    }
                }
            }
        }.awaitAll()
    }

    var succeeded = 0
    val failed = mutableListOf<WarmFailure>()
    for ((result, stop) in outcomes) {
        when (result) {
            is WalkResult.Ok -> succeeded++
            is WalkResult.Error -> failed += WarmFailure(origin, stop, result.kind)
        }
    }
    return WarmReport(succeeded = succeeded, failed = failed)
}

/**
 * Giải mã chuỗi polyline độ chính xác 6 chữ số thập phân (chuẩn Valhalla `polyline6`).
 * Trả danh sách rỗng nếu chuỗi không hợp lệ hoặc bị cắt cụt.
 */
fun decodePolyline6(encoded: String): List<LatLng> {
    if (encoded.isEmpty()) return emptyList()
    val result = mutableListOf<LatLng>()
    var index = 0
    var lat = 0L
    var lng = 0L
    val length = encoded.length

    while (index < length) {
        var b: Int
        var shift = 0
        var deltaLat = 0L
        do {
            if (index >= length || shift > 60) return emptyList()
            b = encoded[index++].code - 63
            if (b < 0) return emptyList()
            deltaLat = deltaLat or ((b and 0x1f).toLong() shl shift)
            shift += 5
        } while (b >= 0x20)
        lat += if ((deltaLat and 1L) != 0L) (deltaLat shr 1).inv() else (deltaLat shr 1)

        shift = 0
        var deltaLng = 0L
        do {
            if (index >= length || shift > 60) return emptyList()
            b = encoded[index++].code - 63
            if (b < 0) return emptyList()
            deltaLng = deltaLng or ((b and 0x1f).toLong() shl shift)
            shift += 5
        } while (b >= 0x20)
        lng += if ((deltaLng and 1L) != 0L) (deltaLng shr 1).inv() else (deltaLng shr 1)

        val latDeg = lat / 1_000_000.0
        val lngDeg = lng / 1_000_000.0
        if (!latDeg.isFinite() || !lngDeg.isFinite() || latDeg !in -90.0..90.0 || lngDeg !in -180.0..180.0) {
            return emptyList()
        }
        result += LatLng(latDeg, lngDeg)
    }
    return result
}

/**
 * Mã hoá danh sách toạ độ thành chuỗi `polyline6` để lưu gọn trong cache Room.
 */
fun encodePolyline6(points: List<LatLng>): String {
    if (points.isEmpty()) return ""
    val sb = StringBuilder()
    var prevLat = 0L
    var prevLng = 0L
    for (point in points) {
        val lat = (point.latitude * 1_000_000.0).roundToLong()
        val lng = (point.longitude * 1_000_000.0).roundToLong()
        encodeSignedValue(lat - prevLat, sb)
        encodeSignedValue(lng - prevLng, sb)
        prevLat = lat
        prevLng = lng
    }
    return sb.toString()
}

private fun encodeSignedValue(value: Long, sb: StringBuilder) {
    var v = if (value < 0L) (value shl 1).inv() else (value shl 1)
    while (v >= 0x20L) {
        sb.append(((0x20L or (v and 0x1fL)) + 63L).toInt().toChar())
        v = v ushr 5
    }
    sb.append((v + 63L).toInt().toChar())
}
