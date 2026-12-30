package com.example.travelgo.domain

import com.example.travelgo.domain.model.Headway
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.domain.model.OperatingHours
import com.example.travelgo.domain.model.RouteDirection
import com.example.travelgo.domain.model.Stop
import java.util.Locale

fun formatFare(fareVnd: Int): String =
    "%,dđ".format(Locale.ROOT, fareVnd).replace(',', '.')

fun formatHeadway(headway: Headway): String =
    if (headway.minimum == headway.maximum) "${headway.minimum} phút"
    else "${headway.minimum} - ${headway.maximum} phút"

private fun clock(minutes: Int) = "%02d:%02d".format(Locale.ROOT, minutes / 60, minutes % 60)

fun formatHours(hours: OperatingHours): String =
    "${clock(hours.startMinutes)} - ${clock(hours.endMinutes)}"

data class RouteSegment(val points: List<LatLng>)
data class DetailVisit(val stop: Stop)
data class DirectionDetail(val visits: List<DetailVisit>, val segments: List<RouteSegment>) {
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
    return DirectionDetail(rows, segments)
}
