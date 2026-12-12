package com.example.travelgo.domain

import com.example.travelgo.domain.model.*
import java.util.Locale

fun formatFare(fare: FareStatus): String = when (fare) {
    is FareStatus.Normal -> "%,dđ".format(Locale.ROOT, fare.amountVnd).replace(',', '.')
    is FareStatus.FareConflict -> fare.rawText
    FareStatus.FareMissing -> "Chưa có dữ liệu giá vé"
}

fun formatHeadway(headway: Headway?): String = when (headway) {
    is Headway.Minutes -> if (headway.minimum == headway.maximum) "${headway.minimum} phút"
        else "${headway.minimum} - ${headway.maximum} phút"
    is Headway.RawText -> headway.rawText
    null -> "Chưa có dữ liệu giãn cách"
}

private fun clock(minutes: Int) = "%02d:%02d".format(Locale.ROOT, minutes / 60, minutes % 60)

fun formatHours(hours: OperatingHours): String = when (hours) {
    is OperatingHours.Minutes -> "${clock(hours.startMinutes)} - ${clock(hours.endMinutes)}"
    is OperatingHours.RawText -> hours.rawText
}

data class RouteSegment(val points: List<LatLng>, val illustrative: Boolean)
data class DetailVisit(val stop: Stop, val synthesized: Boolean)
data class DirectionDetail(val visits: List<DetailVisit>, val segments: List<RouteSegment>) {
    val title = if (visits.size == 1) visits.first().stop.name
        else "${visits.first().stop.name} → ${visits.last().stop.name}"
    val hasIllustrations = segments.any { it.illustrative }
}

fun RouteDirection.detail(stops: Map<Int, Stop>): DirectionDetail {
    val rows = visits.map { DetailVisit(stops.getValue(it.stopId), it.synthesized) }
    val segments = (1 until visits.size).map { index ->
        val from = rows[index - 1]
        val to = rows[index]
        val path = visits[index].segment.path
        if (from.synthesized || to.synthesized || path.size < 2) {
            RouteSegment(listOf(from.stop.location, to.stop.location), true)
        } else RouteSegment(path, false)
    }
    return DirectionDetail(rows, segments)
}
