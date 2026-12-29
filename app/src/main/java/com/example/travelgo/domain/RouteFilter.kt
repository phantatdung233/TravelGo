package com.example.travelgo.domain

import com.example.travelgo.domain.model.FareStatus
import com.example.travelgo.domain.model.Headway
import com.example.travelgo.domain.model.Route
import com.example.travelgo.domain.model.RouteGroup
import java.util.Locale

enum class RouteFilter {
    ALL,
    SAVED,
    SUBSIDIZED,
    VINBUS,
    SPECIAL
}

fun Route.isSubsidized(): Boolean =
    group == RouteGroup.REGULAR && normalizeQuery(type).contains("co tro gia")

fun Route.isVinBus(): Boolean =
    normalizeQuery(operator).contains("vinbus")

fun Route.matchesFilter(filter: RouteFilter, savedRouteIds: Set<Int> = emptySet()): Boolean =
    when (filter) {
        RouteFilter.ALL -> true
        RouteFilter.SAVED -> id in savedRouteIds
        RouteFilter.SUBSIDIZED -> isSubsidized()
        RouteFilter.VINBUS -> isVinBus()
        RouteFilter.SPECIAL -> group == RouteGroup.SPECIAL
    }

fun formatFareCompact(fare: FareStatus): String = when (fare) {
    is FareStatus.Normal -> "%,dđ".format(Locale.ROOT, fare.amountVnd).replace(',', '.')
    is FareStatus.FareConflict -> if (fare.amountVnd > 0) {
        "%,dđ*".format(Locale.ROOT, fare.amountVnd).replace(',', '.')
    } else {
        fare.rawText
    }
    FareStatus.FareMissing -> "Chưa rõ giá"
}

fun formatHeadwayPerTrip(headway: Headway?): String = when (headway) {
    is Headway.Minutes -> if (headway.minimum == headway.maximum) {
        "${headway.minimum} phút/chuyến"
    } else {
        "${headway.minimum}-${headway.maximum} phút/chuyến"
    }
    is Headway.RawText -> headway.rawText
    null -> "Chưa có giãn cách"
}

fun directionTabLabel(index: Int, total: Int, lastStopName: String?): String = when {
    total <= 1 -> if (!lastStopName.isNullOrBlank()) "Chiều đi: $lastStopName" else "Chiều đi"
    index == 0 -> "Chiều đi"
    index == 1 -> "Chiều về"
    else -> "Chiều ${index + 1}"
}
