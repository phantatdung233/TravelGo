package com.travelgo.app.feature.journey.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.travelgo.app.core.designsystem.map.MapFocusOverlay
import com.travelgo.app.core.location.rememberLocationPermissionController
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.LocationPermissionState
import com.travelgo.app.core.model.PlacePoint

@Composable
fun RouteSearchRoute(
    onBack: () -> Unit,
    model: RouteSearchViewModel = hiltViewModel(),
    onOpenHistory: () -> Unit = {},
    onOpenPlanOnMap: ((MapFocusOverlay) -> Unit)? = null,
    onOpenAddressSearch: ((PointSlot) -> Unit)? = null,
    addressSearchContent: (@Composable (
        slot: PointSlot,
        near: LatLng?,
        onSelect: (PlacePoint) -> Unit,
        onDismiss: () -> Unit
    ) -> Unit)? = null
) {
    val state by model.state.collectAsState()
    var pendingPermissionSlot by rememberSaveable { mutableStateOf<PointSlot?>(null) }

    val permissionController = rememberLocationPermissionController(
        onResult = { permissionState ->
            val slot = pendingPermissionSlot
            pendingPermissionSlot = null
            model.onLocationPermissionResult(permissionState = permissionState, pendingSlot = slot)
        }
    )

    fun requestPermissionFor(slot: PointSlot?) {
        val permissionState = permissionController.currentState()
        when {
            permissionState == LocationPermissionState.Granted -> {
                if (slot != null) {
                    model.pickCurrentLocation(slot)
                } else {
                    model.onLocationPermissionResult(LocationPermissionState.Granted, null)
                }
            }
            permissionState == LocationPermissionState.PermanentlyDenied || !permissionController.hasActivity -> {
                model.onLocationPermissionResult(
                    permissionState = permissionState,
                    pendingSlot = null
                )
            }
            else -> {
                pendingPermissionSlot = slot
                permissionController.launchRequest()
            }
        }
    }

    RouteSearchScreen(
        state = state,
        actions = RouteSearchActions(
            onOriginSelected = model::setOrigin,
            onDestinationSelected = model::setDestination,
            onPickCurrentLocation = { slot -> requestPermissionFor(slot) },
            onSwapPoints = model::swapPoints,
            onMaxRoutesSelected = model::setMaxRoutes,
            onSelectPlan = model::selectPlan,
            onSearch = model::search,
            onCancelSearch = model::cancelSearch,
            onOpenSettings = permissionController::openSettings,
            onRequestLocationPermission = { requestPermissionFor(null) },
            onClearLocationNotice = model::clearLocationNotice,
            onBack = onBack,
            onOpenHistory = onOpenHistory,
            onOpenPlanDetail = model::openPlanDetail,
            onClosePlanDetail = model::closePlanDetail,
            onOpenPlanOnMap = onOpenPlanOnMap,
            onOpenAddressSearch = onOpenAddressSearch
        ),
        addressSearchContent = addressSearchContent
    )
}
