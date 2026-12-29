package com.example.travelgo.ui.routesearch

import android.Manifest
import android.content.Context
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.travelgo.TravelGoApplication
import com.example.travelgo.domain.JourneyPlanner
import com.example.travelgo.domain.LocationPermissionState
import com.example.travelgo.domain.PlacePoint
import com.example.travelgo.domain.resolveLocationPermission
import com.example.travelgo.ui.map.hasLocationPermission
import com.example.travelgo.ui.placesearch.PlaceSearchViewModel

@Composable
fun RouteSearchRoute(
    initialFromId: Long?,
    initialToId: Long?,
    onBack: () -> Unit,
    initialOriginPoint: PlacePoint? = null,
    initialDestinationPoint: PlacePoint? = null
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
                    initialOriginPoint = initialOriginPoint,
                    initialDestinationPoint = initialDestinationPoint,
                    searchHistoryRepository = app.searchHistoryRepository,
                    savedStateHandle = createSavedStateHandle()
                )
            }
        }
    )
    val placeSearchModel: PlaceSearchViewModel = viewModel(
        factory = viewModelFactory {
            initializer { PlaceSearchViewModel(app.geocodingProvider) }
        }
    )
    val state by model.state.collectAsState()
    val placeSearchState by placeSearchModel.state.collectAsState()
    val preferences = remember(context) {
        context.getSharedPreferences("map-permission", Context.MODE_PRIVATE)
    }
    var pendingPermissionSlot by rememberSaveable { mutableStateOf<PointSlot?>(null) }

    fun currentPermissionState(): LocationPermissionState = resolveLocationPermission(
        granted = context.hasLocationPermission(),
        hasRequested = preferences.getBoolean("requested", false),
        shouldShowRationale = activity?.let {
            ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.ACCESS_FINE_LOCATION) ||
                ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.ACCESS_COARSE_LOCATION)
        } ?: false
    )

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            context.hasLocationPermission()
        val permissionState = if (granted) {
            LocationPermissionState.Granted
        } else {
            currentPermissionState()
        }
        val slot = pendingPermissionSlot
        pendingPermissionSlot = null
        model.onLocationPermissionResult(permissionState = permissionState, pendingSlot = slot)
    }

    fun requestPermissionFor(slot: PointSlot?) {
        val permissionState = currentPermissionState()
        if (permissionState == LocationPermissionState.Granted) {
            if (slot != null) {
                model.pickCurrentLocation(slot)
            } else {
                model.onLocationPermissionResult(LocationPermissionState.Granted, null)
            }
        } else if (permissionState == LocationPermissionState.PermanentlyDenied || activity == null) {
            model.onLocationPermissionResult(
                permissionState = permissionState,
                pendingSlot = null
            )
        } else {
            preferences.edit().putBoolean("requested", true).apply()
            pendingPermissionSlot = slot
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    RouteSearchScreen(
        state = state,
        onOriginSelected = model::setOrigin,
        onDestinationSelected = model::setDestination,
        onPickCurrentLocation = { slot -> requestPermissionFor(slot) },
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
        onRequestLocationPermission = { requestPermissionFor(null) },
        onClearLocationNotice = model::clearLocationNotice,
        onBack = onBack,
        onOpenPlanDetail = model::openPlanDetail,
        onClosePlanDetail = model::closePlanDetail,
        placeSearchState = placeSearchState,
        onPlaceSearchQueryChange = placeSearchModel::updateQuery,
        onPlaceSearchSubmit = { placeSearchModel.submitSearch(state.currentLocation) },
        onPlaceSearchCancel = placeSearchModel::cancelSearch,
        onPlaceSearchReset = { placeSearchModel.reset() }
    )
}
