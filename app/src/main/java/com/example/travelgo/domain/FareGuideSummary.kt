package com.example.travelgo.domain

import com.example.travelgo.domain.model.Route

data class FareTierSummary(
    val routeCount: Int,
    val minFareVnd: Int?,
    val maxFareVnd: Int?
)

data class FareGuideSummary(
    val totalRoutes: Int,
    val subsidized: FareTierSummary,
    val nonSubsidized: FareTierSummary,
    val vinBus: FareTierSummary,
    val config: PlanningConfig = PlanningConfig()
)

fun summarizeFareGuide(
    routes: List<Route>,
    config: PlanningConfig = PlanningConfig()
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
        config = config
    )
}
