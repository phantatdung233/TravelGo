package com.travelgo.app.feature.routes.domain

import com.travelgo.app.core.model.Route
import com.travelgo.app.core.model.isSubsidized
import com.travelgo.app.core.model.isVinBus

enum class RouteFilter {
    ALL,
    SUBSIDIZED,
    NON_SUBSIDIZED,
    VINBUS,
    SAVED
}

fun Route.matchesFilter(filter: RouteFilter, savedRouteIds: Set<Int> = emptySet()): Boolean =
    when (filter) {
        RouteFilter.ALL -> true
        RouteFilter.SUBSIDIZED -> isSubsidized()
        RouteFilter.NON_SUBSIDIZED -> !isSubsidized()
        RouteFilter.VINBUS -> isVinBus()
        RouteFilter.SAVED -> id in savedRouteIds
    }
