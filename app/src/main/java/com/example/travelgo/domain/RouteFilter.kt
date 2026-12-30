package com.example.travelgo.domain

import com.example.travelgo.domain.model.Headway
import com.example.travelgo.domain.model.Route
import java.util.Locale

enum class RouteFilter {
    ALL,
    SAVED,
    SUBSIDIZED,
    VINBUS
}

fun Route.isSubsidized(): Boolean =
    normalizeQuery(type).contains("co tro gia")

fun Route.isVinBus(): Boolean =
    normalizeQuery(operator).contains("vinbus")

fun Route.matchesFilter(filter: RouteFilter, savedRouteIds: Set<Int> = emptySet()): Boolean =
    when (filter) {
        RouteFilter.ALL -> true
        RouteFilter.SAVED -> id in savedRouteIds
        RouteFilter.SUBSIDIZED -> isSubsidized()
        RouteFilter.VINBUS -> isVinBus()
    }

fun formatFareCompact(fareVnd: Int): String =
    "%,dđ".format(Locale.ROOT, fareVnd).replace(',', '.')

fun formatHeadwayPerTrip(headway: Headway): String =
    if (headway.minimum == headway.maximum) {
        "${headway.minimum} phút/chuyến"
    } else {
        "${headway.minimum}-${headway.maximum} phút/chuyến"
    }

fun directionTabLabel(index: Int): String = when (index) {
    0 -> "Chiều đi"
    1 -> "Chiều về"
    else -> "Chiều ${index + 1}"
}
