package com.travelgo.app.feature.home.ui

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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.travelgo.app.core.location.hasLocationPermission
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.SearchHistoryEntry

@Composable
fun HomeRoute(
    onOpenMapTab: () -> Unit,
    onOpenRouteSearch: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenFareGuide: () -> Unit = {},
    onOpenRecentSearch: (SearchHistoryEntry) -> Unit = {},
    onOpenRoute: (routeId: Int) -> Unit = { _ -> onOpenRouteSearch() },
    onOpenStation: (stationId: Int) -> Unit = {},
    onUseFavoriteAsOrigin: (PlacePoint) -> Unit = {},
    onUseFavoriteAsDestination: (PlacePoint) -> Unit = {},
    onSelectAddress: (PlacePoint) -> Unit = {},
    model: HomeViewModel = hiltViewModel()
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
        onOpenFareGuide = onOpenFareGuide,
        onOpenRecentSearch = onOpenRecentSearch,
        onSearchQueryChange = model::updateSearchQuery,
        onClearSearch = model::clearSearch,
        onRetrySearch = model::retryBaselineLoad,
        onOpenRoute = onOpenRoute,
        onOpenStation = onOpenStation,
        onUseFavoriteAsOrigin = onUseFavoriteAsOrigin,
        onUseFavoriteAsDestination = onUseFavoriteAsDestination,
        onSelectAddress = onSelectAddress
    )
}
