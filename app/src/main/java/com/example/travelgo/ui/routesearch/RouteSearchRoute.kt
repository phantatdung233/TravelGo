package com.example.travelgo.ui.routesearch

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.travelgo.TravelGoApplication
import com.example.travelgo.domain.JourneyPlanner
import com.example.travelgo.ui.map.hasLocationPermission

@Composable
fun RouteSearchRoute(
    initialFromId: Long?,
    initialToId: Long?,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val app = context.applicationContext as TravelGoApplication
    val model: RouteSearchViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                RouteSearchViewModel(
                    dataRepository = app.dataRepository,
                    favoritesRepository = app.favoritesRepository,
                    locationProvider = app.currentLocationProvider,
                    plannerFactory = { data -> JourneyPlanner(data, app.walkRouteProvider) },
                    initialFromId = initialFromId,
                    initialToId = initialToId,
                    savedStateHandle = createSavedStateHandle()
                )
            }
        }
    )
    val state by model.state.collectAsState()
    var pendingPermissionSlot by rememberSaveable { mutableStateOf<PointSlot?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            context.hasLocationPermission()
        val slot = pendingPermissionSlot
        pendingPermissionSlot = null
        model.onLocationPermissionResult(granted = granted, pendingSlot = slot)
    }

    RouteSearchScreen(
        state = state,
        onOriginSelected = model::setOrigin,
        onDestinationSelected = model::setDestination,
        onPickCurrentLocation = { slot ->
            if (context.hasLocationPermission()) {
                model.pickCurrentLocation(slot)
            } else if (activity != null) {
                pendingPermissionSlot = slot
                permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            } else {
                model.onLocationPermissionDenied()
            }
        },
        onSwapPoints = model::swapPoints,
        onRankingModeSelected = model::setRankingMode,
        onSelectPlan = model::selectPlan,
        onSearch = model::search,
        onCancelSearch = model::cancelSearch,
        onOpenSettings = {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                )
            )
        },
        onClearLocationNotice = model::clearLocationNotice,
        onBack = onBack
    )
}
