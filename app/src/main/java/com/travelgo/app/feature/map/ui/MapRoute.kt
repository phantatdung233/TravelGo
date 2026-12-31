package com.travelgo.app.feature.map.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.travelgo.app.core.location.LOCATION_FIX_TIMEOUT_MS
import com.travelgo.app.core.location.ObserveLocationUpdates
import com.travelgo.app.core.location.ObserveNetworkConnectivity
import com.travelgo.app.core.location.rememberLocationPermissionController
import com.travelgo.app.core.model.LocationPermissionState
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.Stop

@Composable
fun MapRoute(
    model: MapViewModel = hiltViewModel(),
    onStation: (Int) -> Unit = {},
    onRoute: (Int) -> Unit = {},
    onOpenRouteSearch: ((Stop?) -> Unit)? = null,
    onSelectAddress: ((PlacePoint) -> Unit)? = null
) {
    val state by model.state.collectAsState()
    val permissionController = rememberLocationPermissionController(
        onResult = model::updatePermission,
        observeLifecycleResume = true,
        autoRequestOnFirstLaunch = true
    )

    ObserveNetworkConnectivity(onOnlineChanged = model::updateConnectivity)

    ObserveLocationUpdates(
        enabled = state.permission == LocationPermissionState.Granted,
        timeoutMillis = LOCATION_FIX_TIMEOUT_MS,
        onLocation = { point ->
            if (point != null) {
                model.updateLocation(point)
            }
        },
        onPermissionRevoked = { model.updatePermission(permissionController.currentState()) },
        onProviderEnabled = { model.updatePermission(LocationPermissionState.Granted) },
        onUnavailable = model::locationUnavailable
    )

    StationMap(
        state = state,
        actions = StationMapActions(
            onOpenSettings = permissionController::openSettings,
            onRetryTiles = { model.updateTileError(false) },
            onTileError = model::updateTileError,
            onStation = onStation,
            onRetry = model::load,
            onSelectStop = model::selectStop,
            onRoute = onRoute,
            onOpenRouteSearch = onOpenRouteSearch,
            onSearchQueryChange = model::updateSearchQuery,
            onSelectAddress = onSelectAddress,
            onRequestPermission = permissionController::requestOrOpenSettings,
            onToggleSavedStop = model::toggleSavedStop,
            onClearFocusOverlay = model::clearFocusOverlay,
            onSelectFocusOverlayLayer = model::selectFocusOverlayLayer
        )
    )
}
