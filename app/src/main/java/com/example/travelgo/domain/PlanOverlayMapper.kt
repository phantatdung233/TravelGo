package com.example.travelgo.domain

import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.domain.model.RouteDirection
import com.example.travelgo.domain.model.Stop

enum class OverlayLineKind {
    WALK,
    BUS_SOLID,
    BUS_ILLUSTRATIVE
}

data class OverlayPolyline(
    val points: List<LatLng>,
    val kind: OverlayLineKind
)

enum class OverlayMarkerKind {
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
    val cameraPoints: List<LatLng> = emptyList(),
    val hasIllustrativeSegments: Boolean = false
) {
    val isEmpty: Boolean get() = polylines.isEmpty() && markers.isEmpty()
}

internal data class ResolvedRideSegments(
    val polylines: List<OverlayPolyline>,
    val hasIllustrativeSegments: Boolean
)

internal fun resolveRideSegments(
    leg: Leg.Ride,
    stopsById: Map<Int, Stop>,
    directionsById: Map<String, RouteDirection>
): ResolvedRideSegments {
    val direction = directionsById[leg.directionId]
    if (direction != null) {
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

        if (boardIdx >= 0 && alightIdx > boardIdx) {
            val polylines = mutableListOf<OverlayPolyline>()
            val openSolid = mutableListOf<LatLng>()
            var hasIllustrative = false

            fun flushSolid() {
                if (openSolid.size >= 2) {
                    polylines += OverlayPolyline(openSolid.toList(), OverlayLineKind.BUS_SOLID)
                }
                openSolid.clear()
            }

            for (i in (boardIdx + 1)..alightIdx) {
                val prevVisit = visits[i - 1]
                val curVisit = visits[i]
                val hasShape = !prevVisit.synthesized &&
                    !curVisit.synthesized &&
                    curVisit.segment.path.size >= 2
                if (hasShape) {
                    for (pt in curVisit.segment.path) {
                        if (openSolid.isEmpty() || openSolid.last() != pt) {
                            openSolid += pt
                        }
                    }
                } else {
                    val prevStop = stopsById[prevVisit.stopId]
                    val curStop = stopsById[curVisit.stopId]
                    if (prevStop != null && curStop != null) {
                        flushSolid()
                        polylines += OverlayPolyline(
                            points = listOf(prevStop.location, curStop.location),
                            kind = OverlayLineKind.BUS_ILLUSTRATIVE
                        )
                        hasIllustrative = true
                    }
                }
            }
            flushSolid()
            return ResolvedRideSegments(polylines, hasIllustrative)
        }
    }

    if (leg.geometry.size >= 2) {
        val kind = if (leg.estimated) OverlayLineKind.BUS_ILLUSTRATIVE else OverlayLineKind.BUS_SOLID
        return ResolvedRideSegments(
            polylines = listOf(OverlayPolyline(leg.geometry, kind)),
            hasIllustrativeSegments = leg.estimated
        )
    }

    val boardStop = stopsById[leg.boardStationId]
    val alightStop = stopsById[leg.alightStationId]
    if (boardStop != null && alightStop != null) {
        return ResolvedRideSegments(
            polylines = listOf(
                OverlayPolyline(
                    points = listOf(boardStop.location, alightStop.location),
                    kind = OverlayLineKind.BUS_ILLUSTRATIVE
                )
            ),
            hasIllustrativeSegments = true
        )
    }

    return ResolvedRideSegments(polylines = emptyList(), hasIllustrativeSegments = false)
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
        var hasIllustrative = false

        for (leg in plan.legs) {
            when (leg) {
                is Leg.Walk -> {
                    if (leg.meters >= MIN_DRAWABLE_WALK_METERS && leg.geometry.distinct().size >= 2) {
                        polylines += OverlayPolyline(leg.geometry, OverlayLineKind.WALK)
                    }
                }
                is Leg.Ride -> {
                    val resolved = resolveRideSegments(leg, stopsById, directionsById)
                    polylines += resolved.polylines
                    if (resolved.hasIllustrativeSegments) hasIllustrative = true
                }
            }
        }

        val markers = mutableListOf<OverlayMarker>()
        markers += OverlayMarker(LatLng(origin.lat, origin.lng), OverlayMarkerKind.ORIGIN, origin.name)

        val rides = plan.legs.filterIsInstance<Leg.Ride>()
        if (rides.isNotEmpty()) {
            val firstRide = rides.first()
            stopsById[firstRide.boardStationId]?.let { stop ->
                markers += OverlayMarker(stop.location, OverlayMarkerKind.BOARD, stop.name)
            }
            for (i in 0 until rides.lastIndex) {
                val alightId = rides[i].alightStationId
                val nextBoardId = rides[i + 1].boardStationId
                if (alightId == nextBoardId) {
                    stopsById[alightId]?.let { stop ->
                        markers += OverlayMarker(stop.location, OverlayMarkerKind.TRANSFER, stop.name)
                    }
                } else {
                    stopsById[alightId]?.let { stop ->
                        markers += OverlayMarker(stop.location, OverlayMarkerKind.TRANSFER, stop.name)
                    }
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
            cameraPoints = bounds.toCameraPoints(),
            hasIllustrativeSegments = hasIllustrative
        )
    }

    private fun CameraBounds?.toCameraPoints(): List<LatLng> = when {
        this == null -> emptyList()
        fixedZoom != null -> listOf(center)
        else -> listOf(LatLng(south, west), LatLng(north, east))
    }
}
