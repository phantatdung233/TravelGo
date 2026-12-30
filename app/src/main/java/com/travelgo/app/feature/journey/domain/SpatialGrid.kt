package com.travelgo.app.feature.journey.domain

import com.travelgo.app.core.domain.haversineMeters
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.Stop
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor

internal class SpatialGrid(stops: List<Stop>, cellMeters: Double) {
    private val latStep = cellMeters / 111_320.0
    private val lngStep = cellMeters / (111_320.0 * cos(Math.toRadians(10.8)).coerceAtLeast(0.1))
    private val buckets: Map<Long, List<Stop>>

    init {
        val map = HashMap<Long, MutableList<Stop>>()
        for (stop in stops) {
            val key = bucketKey(cellLat(stop.location.latitude), cellLng(stop.location.longitude))
            map.getOrPut(key) { mutableListOf() } += stop
        }
        buckets = map
    }

    fun nearby(center: LatLng, radiusMeters: Double): List<Stop> {
        val latRadiusCells = ceil((radiusMeters / 111_320.0) / latStep).toInt() + 1
        val cosLat = cos(Math.toRadians(center.latitude)).coerceAtLeast(0.1)
        val lngRadiusCells = ceil((radiusMeters / (111_320.0 * cosLat)) / lngStep).toInt() + 1
        val cLat = cellLat(center.latitude)
        val cLng = cellLng(center.longitude)
        val matches = mutableListOf<Stop>()
        for (dLat in -latRadiusCells..latRadiusCells) {
            for (dLng in -lngRadiusCells..lngRadiusCells) {
                val bucket = buckets[bucketKey(cLat + dLat, cLng + dLng)] ?: continue
                for (stop in bucket) {
                    if (haversineMeters(center, stop.location) <= radiusMeters + 1e-6) {
                        matches += stop
                    }
                }
            }
        }
        return matches
    }

    private fun cellLat(lat: Double): Int = floor(lat / latStep).toInt()
    private fun cellLng(lng: Double): Int = floor(lng / lngStep).toInt()
    private fun bucketKey(latCell: Int, lngCell: Int): Long =
        (latCell.toLong() shl 32) or (lngCell.toLong() and 0xffffffffL)
}
