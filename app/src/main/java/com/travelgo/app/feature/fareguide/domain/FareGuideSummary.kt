package com.travelgo.app.feature.fareguide.domain

import com.travelgo.app.core.model.Route
import com.travelgo.app.core.model.RoutingDefaults
import com.travelgo.app.core.model.isSubsidized
import com.travelgo.app.core.model.isVinBus

data class FareTierSummary(
    val routeCount: Int,
    val minFareVnd: Int?,
    val maxFareVnd: Int?
)

data class FareGuideRoutingRules(
    val speedKmh: Double = RoutingDefaults.DEFAULT_SPEED_KMH,
    val maxTransferWalkMeters: Int = RoutingDefaults.DEFAULT_MAX_TRANSFER_WALK_METERS,
    val maxEndWalkMeters: Int = RoutingDefaults.DEFAULT_MAX_END_WALK_METERS,
    val maxTransfers: Int = RoutingDefaults.DEFAULT_MAX_TRANSFERS
)

data class FareGuideSummary(
    val totalRoutes: Int,
    val subsidized: FareTierSummary,
    val nonSubsidized: FareTierSummary,
    val vinBus: FareTierSummary,
    val routingRules: FareGuideRoutingRules = FareGuideRoutingRules()
)

fun summarizeFareGuide(
    routes: List<Route>,
    routingRules: FareGuideRoutingRules = FareGuideRoutingRules()
): FareGuideSummary {
    fun tier(subset: List<Route>): FareTierSummary {
        val amounts = subset.map { it.fareVnd }
        return FareTierSummary(
            routeCount = subset.size,
            minFareVnd = amounts.minOrNull(),
            maxFareVnd = amounts.maxOrNull()
        )
    }

    val subsidized = routes.filter { it.isSubsidized() }
    val nonSubsidized = routes.filter { !it.isSubsidized() }
    val vinBus = routes.filter { it.isVinBus() }

    return FareGuideSummary(
        totalRoutes = routes.size,
        subsidized = tier(subsidized),
        nonSubsidized = tier(nonSubsidized),
        vinBus = tier(vinBus),
        routingRules = routingRules
    )
}
