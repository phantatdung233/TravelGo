package com.travelgo.app.feature.routes.domain

import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.RouteDirection
import com.travelgo.app.core.model.Stop

data class RouteSegment(val points: List<LatLng>)

data class DetailVisit(val stop: Stop)

data class DirectionDetail(
    val visits: List<DetailVisit>,
    val segments: List<RouteSegment>,
    val directionIndex: Int? = null
) {
    val title: String = if (visits.size == 1) {
        visits.first().stop.name
    } else {
        "${visits.first().stop.name} → ${visits.last().stop.name}"
    }
}

fun RouteDirection.detail(stops: Map<Int, Stop>): DirectionDetail {
    val rows = visits.map { DetailVisit(stops.getValue(it.stopId)) }
    val segments = (1 until visits.size).map { index ->
        val path = visits[index].segment.path
        RouteSegment(
            if (path.size >= 2) path else listOf(rows[index - 1].stop.location, rows[index].stop.location)
        )
    }
    return DirectionDetail(rows, segments, directionIndex = direction)
}
