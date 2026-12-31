package com.travelgo.app.feature.journey.domain

import com.travelgo.app.core.domain.haversineMeters
import com.travelgo.app.core.model.LatLng
import kotlin.math.roundToLong

const val WALK_CACHE_TTL_MILLIS: Long = 30L * 24L * 60L * 60L * 1000L
const val WALK_CACHE_MATCH_METERS: Double = 8.0
const val WALK_SAME_POINT_METERS: Double = 1.0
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

interface WalkRouteProvider {
    suspend fun route(from: LatLng, to: LatLng): WalkResult
}

fun roundCoord4Key(value: Double): Long = (value * COORD_SCALE_4).roundToLong()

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
