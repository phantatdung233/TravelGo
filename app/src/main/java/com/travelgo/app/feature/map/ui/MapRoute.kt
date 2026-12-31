package com.travelgo.app.feature.map.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.travelgo.app.core.location.hasLocationPermission
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.LocationPermissionState
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.Stop
import com.travelgo.app.core.model.resolveLocationPermission

@Composable
fun MapRoute(
    model: MapViewModel = hiltViewModel(),
    onStation: (Int) -> Unit = {},
    onRoute: (Int) -> Unit = {},
    onOpenRouteSearch: ((Stop?) -> Unit)? = null,
    onSelectAddress: ((PlacePoint) -> Unit)? = null
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by model.state.collectAsState()
    val preferences = remember(context) { context.getSharedPreferences("map-permission", Context.MODE_PRIVATE) }
    val refreshPermission = {
        model.updatePermission(
            resolveLocationPermission(
                granted = context.hasLocationPermission(),
                hasRequested = preferences.getBoolean("requested", false),
                shouldShowRationale = activity?.let {
                    ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.ACCESS_FINE_LOCATION) ||
                        ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.ACCESS_COARSE_LOCATION)
                } ?: false
            )
        )
    }
    val latestRefresh by rememberUpdatedState(refreshPermission)
    val requestPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        latestRefresh()
    }

    LaunchedEffect(Unit) {
        latestRefresh()
        if (!context.hasLocationPermission() && !preferences.getBoolean("requested", false) && activity != null) {
            preferences.edit().putBoolean("requested", true).apply()
            requestPermission.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) latestRefresh()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    DisposableEffect(context) {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        fun refreshNetwork() {
            val capabilities = connectivity?.getNetworkCapabilities(connectivity.activeNetwork)
            model.updateConnectivity(capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true)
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

    DisposableEffect(state.permission, lifecycle, context) {
        val manager = context.getSystemService(LocationManager::class.java)
        val handler = Handler(Looper.getMainLooper())
        val timeout = Runnable { model.locationUnavailable() }
        var listening = false
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                handler.removeCallbacks(timeout)
                model.updateLocation(LatLng(location.latitude, location.longitude))
            }

            override fun onProviderEnabled(provider: String) {
                model.updatePermission(LocationPermissionState.Granted)
                handler.removeCallbacks(timeout)
                handler.postDelayed(timeout, 15000)
            }

            override fun onProviderDisabled(provider: String) {
                if (manager?.getProviders(true)?.none {
                        it == LocationManager.GPS_PROVIDER || it == LocationManager.NETWORK_PROVIDER
                    } == true
                ) {
                    model.locationUnavailable()
                }
            }

            @Deprecated("Required on API 26")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }
        fun stop() {
            handler.removeCallbacks(timeout)
            manager?.removeUpdates(listener)
            listening = false
        }
        fun start() {
            if (listening || state.permission != LocationPermissionState.Granted || manager == null) return
            if (!context.hasLocationPermission()) {
                latestRefresh()
                return
            }
            try {
                val providers = manager.getProviders(false).filter {
                    it == LocationManager.GPS_PROVIDER || it == LocationManager.NETWORK_PROVIDER
                }
                val last = providers.mapNotNull { manager.getLastKnownLocation(it) }
                    .maxByOrNull { it.elapsedRealtimeNanos }
                last?.let { listener.onLocationChanged(it) }
                providers.forEach { manager.requestLocationUpdates(it, 5000L, 10f, listener, Looper.getMainLooper()) }
                listening = true
                if (last == null) handler.postDelayed(timeout, 15000)
            } catch (_: SecurityException) {
                latestRefresh()
                model.locationUnavailable()
            } catch (_: IllegalArgumentException) {
                model.locationUnavailable()
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> start()
                Lifecycle.Event.ON_PAUSE -> stop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) start()
        onDispose {
            lifecycle.removeObserver(observer)
            stop()
        }
    }

    StationMap(
        state = state,
        onSelectStop = model::selectStop,
        onRetry = model::load,
        onStation = onStation,
        onRoute = onRoute,
        onOpenRouteSearch = onOpenRouteSearch,
        onSearchQueryChange = model::updateSearchQuery,
        onSelectAddress = onSelectAddress,
        onRequestPermission = {
            if (state.permission == LocationPermissionState.PermanentlyDenied || activity == null) {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))
                )
            } else {
                preferences.edit().putBoolean("requested", true).apply()
                requestPermission.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }
        },
        onOpenSettings = {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))
            )
        },
        onRetryTiles = { model.updateTileError(false) },
        onTileError = model::updateTileError,
        onToggleSavedStop = model::toggleSavedStop,
        onClearFocusOverlay = model::clearFocusOverlay,
        onSelectFocusOverlayLayer = model::selectFocusOverlayLayer
    )
}
