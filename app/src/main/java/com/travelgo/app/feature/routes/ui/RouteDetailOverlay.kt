package com.travelgo.app.feature.routes.ui

import com.travelgo.app.core.designsystem.map.MapFocusLayer
import com.travelgo.app.core.designsystem.map.MapFocusOverlay
import com.travelgo.app.core.designsystem.map.MapLineRole
import com.travelgo.app.core.designsystem.map.MapMarker
import com.travelgo.app.core.designsystem.map.MapMarkerRole
import com.travelgo.app.core.designsystem.map.MapPolyline
import com.travelgo.app.core.designsystem.map.MapSimulatedRouteRef
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.Route
import com.travelgo.app.core.model.computeCameraBounds
import com.travelgo.app.core.model.directionTabLabel
import com.travelgo.app.feature.routes.domain.DirectionDetail

fun DirectionDetail.toMapFocusOverlay(
    route: Route,
    directionIndex: Int,
    lineRole: MapLineRole = MapLineRole.Primary
): MapFocusOverlay {
    val polylines = segments.map { segment ->
        MapPolyline(points = segment.points, role = lineRole, dashed = false)
    }
    val markers = buildDirectionMarkers(this)
    val allPoints = visits.map { it.stop.location } + segments.flatMap { it.points }
    val resolvedDirectionIndex = this.directionIndex ?: directionIndex
    return MapFocusOverlay(
        title = "Tuyến ${route.routeNo} · ${directionTabLabel(directionIndex)}",
        subtitle = route.name,
        polylines = polylines,
        markers = markers,
        cameraPoints = computeFocusCameraPoints(allPoints),
        simulatedRoute = MapSimulatedRouteRef(
            routeId = route.id,
            directionIndex = resolvedDirectionIndex
        )
    )
}

fun toMultiDirectionMapFocusOverlay(
    route: Route,
    directions: List<DirectionDetail>,
    selectedIndex: Int
): MapFocusOverlay {
    if (directions.isEmpty()) {
        return MapFocusOverlay(title = "Tuyến ${route.routeNo}", subtitle = route.name)
    }
    if (directions.size == 1) {
        val first = directions.first()
        return first.toMapFocusOverlay(route = route, directionIndex = first.directionIndex ?: 0)
    }

    val safeSelected = selectedIndex.coerceIn(0, directions.lastIndex)
    val outbound = directions[0]
    val inbound = directions[1]
    val outboundDirectionIndex = outbound.directionIndex ?: 0
    val inboundDirectionIndex = inbound.directionIndex ?: 1

    val outboundOverlay = outbound.toMapFocusOverlay(
        route = route,
        directionIndex = 0,
        lineRole = MapLineRole.Outbound
    )
    val inboundOverlay = inbound.toMapFocusOverlay(
        route = route,
        directionIndex = 1,
        lineRole = MapLineRole.Return
    )

    val combinedPolylines = outboundOverlay.polylines + inboundOverlay.polylines
    val combinedMarkers = buildCombinedMarkers(outboundOverlay.markers, inboundOverlay.markers)
    val combinedPoints = (outbound.visits.map { it.stop.location } +
        outbound.segments.flatMap { it.points } +
        inbound.visits.map { it.stop.location } +
        inbound.segments.flatMap { it.points })
    val combinedCameraPoints = computeFocusCameraPoints(combinedPoints)

    val layers = listOf(
        MapFocusLayer(
            id = "direction-0",
            label = directionTabLabel(0),
            polylines = outboundOverlay.polylines,
            markers = outboundOverlay.markers,
            cameraPoints = outboundOverlay.cameraPoints,
            indicatorRole = MapLineRole.Outbound,
            simulatedRoute = MapSimulatedRouteRef(
                routeId = route.id,
                directionIndex = outboundDirectionIndex
            )
        ),
        MapFocusLayer(
            id = "direction-1",
            label = directionTabLabel(1),
            polylines = inboundOverlay.polylines,
            markers = inboundOverlay.markers,
            cameraPoints = inboundOverlay.cameraPoints,
            indicatorRole = MapLineRole.Return,
            simulatedRoute = MapSimulatedRouteRef(
                routeId = route.id,
                directionIndex = inboundDirectionIndex
            )
        ),
        MapFocusLayer(
            id = "direction-both",
            label = "Cả 2",
            polylines = combinedPolylines,
            markers = combinedMarkers,
            cameraPoints = combinedCameraPoints,
            indicatorRole = null,
            simulatedRoute = MapSimulatedRouteRef(
                routeId = route.id,
                directionIndex = null
            )
        )
    )

    val active = layers[safeSelected]
    return MapFocusOverlay(
        title = "Tuyến ${route.routeNo}",
        subtitle = route.name,
        polylines = active.polylines,
        markers = active.markers,
        cameraPoints = active.cameraPoints,
        layers = layers,
        activeLayerIndex = safeSelected
    )
}

private fun buildDirectionMarkers(detail: DirectionDetail): List<MapMarker> = buildList {
    if (detail.visits.size > 2) {
        for (i in 1 until detail.visits.lastIndex) {
            val stop = detail.visits[i].stop
            add(MapMarker(point = stop.location, role = MapMarkerRole.Intermediate, label = stop.name))
        }
    }
    detail.visits.firstOrNull()?.stop?.let { start ->
        add(MapMarker(point = start.location, role = MapMarkerRole.Secondary, label = start.name))
    }
    if (detail.visits.size >= 2) {
        val end = detail.visits.last().stop
        add(MapMarker(point = end.location, role = MapMarkerRole.Neutral, label = end.name))
    }
}

private fun buildCombinedMarkers(
    outboundMarkers: List<MapMarker>,
    inboundMarkers: List<MapMarker>
): List<MapMarker> {
    // Khi xem cả 2 chiều cùng lúc, hai đầu tuyến đều là bến đầu/cuối hai chiều nên không hiển thị cờ đích (Neutral).
    val terminals = (outboundMarkers + inboundMarkers)
        .filter { it.role != MapMarkerRole.Intermediate }
        .distinctBy { it.point.latitude to it.point.longitude }
        .map { marker -> marker.copy(role = MapMarkerRole.Secondary) }
    val terminalKeys = terminals.map { it.point.latitude to it.point.longitude }.toSet()
    val intermediates = (outboundMarkers + inboundMarkers)
        .filter { it.role == MapMarkerRole.Intermediate }
        .filterNot { (it.point.latitude to it.point.longitude) in terminalKeys }
        .distinctBy { it.point.latitude to it.point.longitude }
    return intermediates + terminals
}

private fun computeFocusCameraPoints(points: List<LatLng>): List<LatLng> {
    val bounds = computeCameraBounds(points)
    return when {
        bounds == null -> emptyList()
        bounds.fixedZoom != null -> listOf(bounds.center)
        else -> listOf(LatLng(bounds.south, bounds.west), LatLng(bounds.north, bounds.east))
    }
}
