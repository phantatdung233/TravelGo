package com.travelgo.app.feature.journey.domain

import com.travelgo.app.core.model.CameraBounds
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.RouteDirection
import com.travelgo.app.core.model.Stop
import com.travelgo.app.core.model.computeCameraBounds

enum class OverlayLineKind {
    WALK,
    BUS_SOLID
}

data class OverlayPolyline(
    val points: List<LatLng>,
    val kind: OverlayLineKind
)

enum class OverlayMarkerKind {
    INTERMEDIATE,
    ORIGIN,
    BOARD,
    TRANSFER,
    ALIGHT,
    DESTINATION
}

data class OverlayMarker(
    val point: LatLng,
    val kind: OverlayMarkerKind,
    val label: String
)

data class PlanOverlay(
    val polylines: List<OverlayPolyline> = emptyList(),
    val markers: List<OverlayMarker> = emptyList(),
    val cameraBounds: CameraBounds? = null,
    val cameraPoints: List<LatLng> = emptyList()
) {
    val isEmpty: Boolean get() = polylines.isEmpty() && markers.isEmpty()
}

private fun resolveRideVisitRange(
    leg: Leg.Ride,
    directionsById: Map<String, RouteDirection>
): Pair<RouteDirection, IntRange>? {
    val direction = directionsById[leg.directionId] ?: return null
    val visits = direction.visits
    val exactBoardIdx = visits.indices.firstOrNull { idx ->
        visits[idx].stopId == leg.boardStationId &&
            idx + leg.stopCount < visits.size &&
            visits[idx + leg.stopCount].stopId == leg.alightStationId
    }
    val boardIdx = exactBoardIdx ?: visits.indexOfFirst { it.stopId == leg.boardStationId }
    val alightIdx = if (exactBoardIdx != null) {
        exactBoardIdx + leg.stopCount
    } else if (boardIdx >= 0) {
        (boardIdx + 1 until visits.size).firstOrNull { visits[it].stopId == leg.alightStationId } ?: -1
    } else {
        -1
    }
    return if (boardIdx >= 0 && alightIdx > boardIdx) {
        direction to (boardIdx..alightIdx)
    } else {
        null
    }
}

internal fun resolveRideSegments(
    leg: Leg.Ride,
    stopsById: Map<Int, Stop>,
    directionsById: Map<String, RouteDirection>
): List<OverlayPolyline> {
    val resolved = resolveRideVisitRange(leg, directionsById)
    if (resolved != null) {
        val (direction, range) = resolved
        val visits = direction.visits
        val solid = mutableListOf<LatLng>()
        for (i in (range.first + 1)..range.last) {
            val path = visits[i].segment.path
            val segPoints = if (path.size >= 2) path else listOfNotNull(
                stopsById[visits[i - 1].stopId]?.location,
                stopsById[visits[i].stopId]?.location
            )
            for (pt in segPoints) {
                if (solid.isEmpty() || solid.last() != pt) {
                    solid += pt
                }
            }
        }
        if (solid.size >= 2) {
            return listOf(OverlayPolyline(solid, OverlayLineKind.BUS_SOLID))
        }
    }

    if (leg.geometry.size >= 2) {
        return listOf(OverlayPolyline(leg.geometry, OverlayLineKind.BUS_SOLID))
    }

    val boardStop = stopsById[leg.boardStationId]
    val alightStop = stopsById[leg.alightStationId]
    if (boardStop != null && alightStop != null) {
        return listOf(
            OverlayPolyline(listOf(boardStop.location, alightStop.location), OverlayLineKind.BUS_SOLID)
        )
    }

    return emptyList()
}

object PlanOverlayMapper {
    const val MIN_DRAWABLE_WALK_METERS: Double = 1.0

    fun mapEndpointsOnly(origin: PlacePoint?, destination: PlacePoint?): PlanOverlay {
        val markers = buildList {
            if (origin != null) {
                add(OverlayMarker(LatLng(origin.lat, origin.lng), OverlayMarkerKind.ORIGIN, origin.name))
            }
            if (destination != null) {
                add(OverlayMarker(LatLng(destination.lat, destination.lng), OverlayMarkerKind.DESTINATION, destination.name))
            }
        }
        val points = markers.map { it.point }
        val bounds = computeCameraBounds(points)
        return PlanOverlay(
            markers = markers,
            cameraBounds = bounds,
            cameraPoints = bounds.toCameraPoints()
        )
    }

    fun map(
        plan: Plan,
        origin: PlacePoint,
        destination: PlacePoint,
        stopsById: Map<Int, Stop>,
        directionsById: Map<String, RouteDirection>
    ): PlanOverlay {
        val polylines = mutableListOf<OverlayPolyline>()

        for (leg in plan.legs) {
            when (leg) {
                is Leg.Walk -> {
                    if (leg.meters >= MIN_DRAWABLE_WALK_METERS && leg.geometry.distinct().size >= 2) {
                        polylines += OverlayPolyline(leg.geometry, OverlayLineKind.WALK)
                    }
                }
                is Leg.Ride -> {
                    polylines += resolveRideSegments(leg, stopsById, directionsById)
                }
            }
        }

        val markers = mutableListOf<OverlayMarker>()
        val rides = plan.legs.filterIsInstance<Leg.Ride>()
        val majorStopIds = buildSet {
            rides.forEach { ride ->
                add(ride.boardStationId)
                add(ride.alightStationId)
            }
        }
        val emittedIntermediateIds = mutableSetOf<Int>()
        for (ride in rides) {
            val resolved = resolveRideVisitRange(ride, directionsById) ?: continue
            val (direction, range) = resolved
            for (i in (range.first + 1) until range.last) {
                val stopId = direction.visits[i].stopId
                if (stopId in majorStopIds || !emittedIntermediateIds.add(stopId)) continue
                stopsById[stopId]?.let { stop ->
                    markers += OverlayMarker(stop.location, OverlayMarkerKind.INTERMEDIATE, stop.name)
                }
            }
        }

        markers += OverlayMarker(LatLng(origin.lat, origin.lng), OverlayMarkerKind.ORIGIN, origin.name)

        if (rides.isNotEmpty()) {
            val firstRide = rides.first()
            stopsById[firstRide.boardStationId]?.let { stop ->
                markers += OverlayMarker(stop.location, OverlayMarkerKind.BOARD, stop.name)
            }
            for (i in 0 until rides.lastIndex) {
                val alightId = rides[i].alightStationId
                val nextBoardId = rides[i + 1].boardStationId
                stopsById[alightId]?.let { stop ->
                    markers += OverlayMarker(stop.location, OverlayMarkerKind.TRANSFER, stop.name)
                }
                if (nextBoardId != alightId) {
                    stopsById[nextBoardId]?.let { stop ->
                        markers += OverlayMarker(stop.location, OverlayMarkerKind.TRANSFER, stop.name)
                    }
                }
            }
            val lastRide = rides.last()
            stopsById[lastRide.alightStationId]?.let { stop ->
                markers += OverlayMarker(stop.location, OverlayMarkerKind.ALIGHT, stop.name)
            }
        }

        markers += OverlayMarker(LatLng(destination.lat, destination.lng), OverlayMarkerKind.DESTINATION, destination.name)

        val allPoints = polylines.flatMap { it.points } + markers.map { it.point }
        val bounds = computeCameraBounds(allPoints)
        return PlanOverlay(
            polylines = polylines,
            markers = markers,
            cameraBounds = bounds,
            cameraPoints = bounds.toCameraPoints()
        )
    }

    private fun CameraBounds?.toCameraPoints(): List<LatLng> = when {
        this == null -> emptyList()
        fixedZoom != null -> listOf(center)
        else -> listOf(LatLng(south, west), LatLng(north, east))
    }
}
