package com.example.travelgo.domain.model

data class LatLng(val latitude: Double, val longitude: Double)

data class Stop(
    val id: Int,
    val name: String,
    val address: String,
    val location: LatLng,
    val searchKey: String
)

enum class RouteGroup { REGULAR, SPECIAL }

sealed interface FareStatus {
    data class Normal(val amountVnd: Int) : FareStatus
    data class FareConflict(val amountVnd: Int, val rawText: String) : FareStatus
    data object FareMissing : FareStatus
}

sealed interface Headway {
    data class Minutes(val minimum: Int, val maximum: Int) : Headway
    data class RawText(val rawText: String) : Headway
}

sealed interface OperatingHours {
    data class Minutes(val startMinutes: Int, val endMinutes: Int) : OperatingHours
    data class RawText(val rawText: String) : OperatingHours
}

data class Route(
    val id: Int,
    val routeNo: String,
    val name: String,
    val type: String,
    val group: RouteGroup,
    val operator: String,
    val fare: FareStatus,
    val headway: Headway?,
    val operatingHours: OperatingHours,
    val timeOfTrip: String,
    val totalTrip: String,
    val timetableIn: String,
    val timetableOut: String,
    val directionIds: List<String>
)

data class SynthesizedFrom(val direction: Int, val stationOrder: Int)

/** Shape ending at this visit. The first visit has an empty path. */
data class ShapeSegment(val path: List<LatLng>, val lengthMeters: Double)

data class StopVisit(
    val stopId: Int,
    val stationOrder: Int,
    val segment: ShapeSegment,
    val synthesized: Boolean,
    val synthesizedFrom: SynthesizedFrom?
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
