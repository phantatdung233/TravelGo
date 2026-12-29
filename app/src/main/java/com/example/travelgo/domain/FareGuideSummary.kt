package com.example.travelgo.domain

import com.example.travelgo.domain.model.FareStatus
import com.example.travelgo.domain.model.Route
import com.example.travelgo.domain.model.RouteGroup

data class FareTierSummary(
    val routeCount: Int,
    val minFareVnd: Int?,
    val maxFareVnd: Int?
)

data class FareGuideSummary(
    val totalRoutes: Int,
    val subsidized: FareTierSummary,
    val nonSubsidizedRegular: FareTierSummary,
    val vinBus: FareTierSummary,
    val special: FareTierSummary,
    val config: PlanningConfig = PlanningConfig()
)

fun summarizeFareGuide(
    routes: List<Route>,
    config: PlanningConfig = PlanningConfig()
): FareGuideSummary {
    fun tier(subset: List<Route>): FareTierSummary {
        val amounts = subset.mapNotNull { route ->
            when (val fare = route.fare) {
                is FareStatus.Normal -> fare.amountVnd
                is FareStatus.FareConflict -> fare.amountVnd.takeIf { it > 0 }
                FareStatus.FareMissing -> null
            }
        }
        return FareTierSummary(
            routeCount = subset.size,
            minFareVnd = amounts.minOrNull(),
            maxFareVnd = amounts.maxOrNull()
        )
    }

    val subsidized = routes.filter { it.isSubsidized() }
    val nonSubsidizedRegular = routes.filter { it.group == RouteGroup.REGULAR && !it.isSubsidized() }
    val vinBus = routes.filter { it.isVinBus() }
    val special = routes.filter { it.group == RouteGroup.SPECIAL }

    return FareGuideSummary(
        totalRoutes = routes.size,
        subsidized = tier(subsidized),
        nonSubsidizedRegular = tier(nonSubsidizedRegular),
        vinBus = tier(vinBus),
        special = tier(special),
        config = config
    )
}
