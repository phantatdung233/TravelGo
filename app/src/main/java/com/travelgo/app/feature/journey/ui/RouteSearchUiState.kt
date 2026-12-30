package com.travelgo.app.feature.journey.ui

import com.travelgo.app.core.model.FavoritePlace
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.LocationPermissionState
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.Stop
import com.travelgo.app.feature.journey.domain.Plan
import com.travelgo.app.feature.journey.domain.PlanOverlay
import com.travelgo.app.feature.journey.domain.PlanTimeline
import com.travelgo.app.feature.journey.domain.RankingMode

enum class PointSlot {
    ORIGIN,
    DESTINATION
}

sealed interface RouteSearchStatus {
    data object Idle : RouteSearchStatus
    data object Resolving : RouteSearchStatus
    data class Ready(
        val plans: List<Plan>,
        val selectedIndex: Int = 0,
        val rankingMode: RankingMode = RankingMode.FEWEST_TRANSFERS
    ) : RouteSearchStatus

    data object NoRoute : RouteSearchStatus
    data object OriginTooFar : RouteSearchStatus
    data object DestinationTooFar : RouteSearchStatus
    data object WalkUnavailable : RouteSearchStatus
    data object DataUnavailable : RouteSearchStatus
    data class LocationPermissionDenied(
        val permissionState: LocationPermissionState = LocationPermissionState.Denied
    ) : RouteSearchStatus
}

data class RouteSearchUiState(
    val origin: PlacePoint? = null,
    val destination: PlacePoint? = null,
    val rankingMode: RankingMode = RankingMode.FEWEST_TRANSFERS,
    val status: RouteSearchStatus = RouteSearchStatus.Idle,
    val favorites: List<FavoritePlace> = emptyList(),
    val stations: List<Stop> = emptyList(),
    val routeNumbersById: Map<Int, String> = emptyMap(),
    val currentLocation: LatLng? = null,
    val locationNotice: String? = null,
    val selectedPlanOverlay: PlanOverlay = PlanOverlay(),
    val selectedPlanTimeline: PlanTimeline? = null,
    val isPlanDetailOpen: Boolean = false
) {
    val canSearch: Boolean
        get() = origin != null && destination != null && status !is RouteSearchStatus.Resolving
}
