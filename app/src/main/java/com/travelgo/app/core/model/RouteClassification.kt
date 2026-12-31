package com.travelgo.app.core.model

fun Route.isSubsidized(): Boolean =
    normalizeQuery(type).contains("co tro gia")

fun Route.isVinBus(): Boolean =
    normalizeQuery(operator).contains("vinbus")

object RoutingDefaults {
    const val DEFAULT_SPEED_KMH: Double = 18.0
    const val DEFAULT_MAX_TRANSFER_WALK_METERS: Int = 200
    const val DEFAULT_MAX_END_WALK_METERS: Int = 800
    const val DEFAULT_MAX_TRANSFERS: Int = 1
}
