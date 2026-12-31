package com.travelgo.app.core.model

data class LatLng(val latitude: Double, val longitude: Double)

data class Stop(
    val id: Int,
    val name: String,
    val address: String,
    val location: LatLng,
    val searchKey: String
)

data class Headway(val minimum: Int, val maximum: Int)

fun Headway.averageMinutes(defaultMinutes: Double = 15.0): Double = when {
    minimum > 0 && maximum >= minimum -> (minimum + maximum) / 2.0
    minimum > 0 -> minimum.toDouble()
    maximum > 0 -> maximum.toDouble()
    else -> defaultMinutes
}

data class OperatingHours(val startMinutes: Int, val endMinutes: Int)

data class Route(
    val id: Int,
    val routeNo: String,
    val name: String,
    val type: String,
    val operator: String,
    val fareVnd: Int,
    val headway: Headway,
    val operatingHours: OperatingHours,
    val timeOfTrip: String,
    val totalTrip: String,
    val timetableIn: String,
    val timetableOut: String,
    val directionIds: List<String>
)

/** Shape ending at this visit. The first visit has an empty path. */
data class ShapeSegment(val path: List<LatLng>, val lengthMeters: Double)

data class StopVisit(
    val stopId: Int,
    val stationOrder: Int,
    val segment: ShapeSegment
)

data class RouteDirection(
    val id: String,
    val routeId: Int,
    val direction: Int,
    val name: String,
    val visits: List<StopVisit>
)

data class DatasetCounts(
    val routes: Int,
    val directions: Int,
    val stops: Int,
    val stopVisits: Int
)

data class DatasetFile(val sizeBytes: Long, val sha256: String)

data class DatasetManifest(
    val version: String,
    val releasedAt: String,
    val sizeBytes: Long,
    val files: Map<String, DatasetFile>,
    val counts: DatasetCounts,
    val collectedAt: String? = null
)

data class BaselineData(
    val manifest: DatasetManifest,
    val stops: List<Stop>,
    val directions: List<RouteDirection>,
    val routes: List<Route>
)
