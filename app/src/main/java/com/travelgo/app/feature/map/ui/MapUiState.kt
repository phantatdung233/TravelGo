package com.travelgo.app.feature.map.ui

import com.travelgo.app.core.designsystem.map.MapFocusOverlay
import com.travelgo.app.core.domain.NearbyStop
import com.travelgo.app.core.domain.SearchIndex
import com.travelgo.app.core.domain.SimulatedBusTracker
import com.travelgo.app.core.domain.StationIndex
import com.travelgo.app.core.domain.haversineMeters
import com.travelgo.app.core.domain.nearbyStops
import com.travelgo.app.core.model.AddressSearchState
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.LocationPermissionState

sealed interface MapStatus {
    data object Loading : MapStatus
    data object Empty : MapStatus
    data object Error : MapStatus
    data object Success : MapStatus
}

data class MapUiState(
    val permission: LocationPermissionState = LocationPermissionState.Denied,
    val myLocation: LatLng? = null,
    val locating: Boolean = false,
    val online: Boolean = true,
    val tileError: Boolean = false,
    val locationUnavailable: Boolean = false,
    val index: StationIndex? = null,
    val radius: Int? = null,
    val stationsFailed: Boolean = false,
    val saveFailed: Boolean = false,
    val selectedStopId: Int? = null,
    val searchIndex: SearchIndex? = null,
    val savedStopIds: Set<Int> = emptySet(),
    val searchQuery: String = "",
    val addressSearchState: AddressSearchState = AddressSearchState.Idle,
    val focusOverlay: MapFocusOverlay? = null,
    val busTracker: SimulatedBusTracker? = null
) {
    val status: MapStatus
        get() = when {
            locating -> MapStatus.Loading
            permission != LocationPermissionState.Granted || !online || tileError || locationUnavailable -> MapStatus.Error
            myLocation == null -> MapStatus.Empty
            else -> MapStatus.Success
        }

    fun resolveFocusedStop(center: LatLng?): NearbyStop? {
        val currentIndex = index ?: return null
        val explicit = selectedStopId?.let { currentIndex.stops[it] }
        if (explicit != null) {
            val meters = center?.let { haversineMeters(it, explicit.location) } ?: 0.0
            return NearbyStop(explicit, meters)
        }
        val anchor = center ?: return null
        return nearbyStops(currentIndex.stops.values, anchor, FOCUSED_STOP_RADIUS_METERS).firstOrNull()
    }

    companion object {
        private const val FOCUSED_STOP_RADIUS_METERS = 5_000
    }
}
