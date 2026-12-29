package com.example.travelgo.ui.home

import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.travelgo.TravelGoApplication
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.ui.map.hasLocationPermission

@Composable
fun HomeRoute(
    onOpenMapTab: () -> Unit,
    onOpenRouteSearch: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenRoutesTab: () -> Unit = {},
    onOpenCommute: (fromId: Long, toId: Long) -> Unit = { _, _ -> },
    onOpenRoute: (routeId: Int) -> Unit = { _ -> onOpenRouteSearch() },
    onOpenStation: (stationId: Int) -> Unit = {},
    onUseFavoriteAsOrigin: (placeId: Long) -> Unit = {},
    onUseFavoriteAsDestination: (placeId: Long) -> Unit = {},
    onFindAddress: (query: String) -> Unit = {},
    model: HomeViewModel = run {
        val app = LocalContext.current.applicationContext as TravelGoApplication
        viewModel(factory = viewModelFactory {
            initializer {
                HomeViewModel(
                    favoritesRepository = app.favoritesRepository,
                    dataRepository = app.dataRepository
                )
            }
        })
    }
) {
    val context = LocalContext.current
    val state by model.state.collectAsState()
    var online by remember { mutableStateOf(true) }

    DisposableEffect(context, model) {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        fun refreshNetwork() {
            val capabilities = connectivity?.getNetworkCapabilities(connectivity.activeNetwork)
            val isOnline = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            online = isOnline
            if (isOnline) {
                model.updateTileError(false)
            }
        }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = refreshNetwork()
            override fun onLost(network: Network) = refreshNetwork()
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) = refreshNetwork()
        }
        refreshNetwork()
        connectivity?.registerDefaultNetworkCallback(callback)
        onDispose { connectivity?.unregisterNetworkCallback(callback) }
    }

    LifecycleResumeEffect(context, model) {
        val manager = context.getSystemService(LocationManager::class.java)
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                model.updateLocation(LatLng(location.latitude, location.longitude))
            }

            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit

            @Deprecated("Required on API 26")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }
        if (manager != null && context.hasLocationPermission()) {
            try {
                val providers = manager.getProviders(false).filter {
                    it == LocationManager.GPS_PROVIDER || it == LocationManager.NETWORK_PROVIDER
                }
                val lastLocation = providers.mapNotNull(manager::getLastKnownLocation)
                    .maxByOrNull { it.elapsedRealtimeNanos }
                model.updateLocation(lastLocation?.let { LatLng(it.latitude, it.longitude) })
                providers.forEach {
                    manager.requestLocationUpdates(it, 5000L, 10f, listener, Looper.getMainLooper())
                }
            } catch (_: SecurityException) {
                model.updateLocation(null)
            }
        } else {
            model.updateLocation(null)
        }
        onPauseOrDispose { manager?.removeUpdates(listener) }
    }

    HomeScreen(
        state = state,
        online = online,
        onOpenMapTab = onOpenMapTab,
        onOpenRouteSearch = onOpenRouteSearch,
        onOpenFavorites = onOpenFavorites,
        onTileError = model::updateTileError,
        onOpenRoutesTab = onOpenRoutesTab,
        onOpenCommute = onOpenCommute,
        onSearchQueryChange = model::updateSearchQuery,
        onClearSearch = model::clearSearch,
        onRetrySearch = model::retryBaselineLoad,
        onOpenRoute = onOpenRoute,
        onOpenStation = onOpenStation,
        onUseFavoriteAsOrigin = onUseFavoriteAsOrigin,
        onUseFavoriteAsDestination = onUseFavoriteAsDestination,
        onFindAddress = onFindAddress
    )
}
