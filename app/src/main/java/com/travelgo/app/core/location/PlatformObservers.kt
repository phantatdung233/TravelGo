package com.travelgo.app.core.location

import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.travelgo.app.core.model.LatLng

@Composable
fun ObserveNetworkConnectivity(
    onOnlineChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val latestOnOnlineChanged by rememberUpdatedState(onOnlineChanged)

    DisposableEffect(context) {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        fun refreshNetwork() {
            val capabilities = connectivity?.getNetworkCapabilities(connectivity.activeNetwork)
            val isOnline = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            latestOnOnlineChanged(isOnline)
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
}

@Composable
fun ObserveLocationUpdates(
    enabled: Boolean,
    onLocation: (LatLng?) -> Unit,
    timeoutMillis: Long? = null,
    emitNullWhenUnavailable: Boolean = false,
    onPermissionRevoked: () -> Unit = {},
    onProviderEnabled: () -> Unit = {},
    onUnavailable: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val latestOnLocation by rememberUpdatedState(onLocation)
    val latestOnPermissionRevoked by rememberUpdatedState(onPermissionRevoked)
    val latestOnProviderEnabled by rememberUpdatedState(onProviderEnabled)
    val latestOnUnavailable by rememberUpdatedState(onUnavailable)

    DisposableEffect(enabled, lifecycle, context, timeoutMillis, emitNullWhenUnavailable) {
        val manager = context.getSystemService(LocationManager::class.java)
        val handler = Handler(Looper.getMainLooper())
        val timeoutRunnable = Runnable { latestOnUnavailable() }
        var listening = false

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                handler.removeCallbacks(timeoutRunnable)
                latestOnLocation(LatLng(location.latitude, location.longitude))
            }

            override fun onProviderEnabled(provider: String) {
                latestOnProviderEnabled()
                if (timeoutMillis != null) {
                    handler.removeCallbacks(timeoutRunnable)
                    handler.postDelayed(timeoutRunnable, timeoutMillis)
                }
            }

            override fun onProviderDisabled(provider: String) {
                if (manager?.supportedLocationProviders(enabledOnly = true)?.isEmpty() == true) {
                    latestOnUnavailable()
                }
            }

            @Deprecated("Required on API 26")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }

        fun stop() {
            handler.removeCallbacks(timeoutRunnable)
            manager?.removeUpdates(listener)
            listening = false
        }

        fun start() {
            if (listening || !enabled) return
            if (manager == null) {
                if (emitNullWhenUnavailable) latestOnLocation(null)
                return
            }
            if (!context.hasLocationPermission()) {
                latestOnPermissionRevoked()
                if (emitNullWhenUnavailable) latestOnLocation(null)
                return
            }
            try {
                val providers = manager.supportedLocationProviders(enabledOnly = false)
                val last = manager.bestLastKnownLocation()
                if (last != null) {
                    listener.onLocationChanged(last)
                } else if (emitNullWhenUnavailable) {
                    latestOnLocation(null)
                }
                providers.forEach { provider ->
                    manager.requestLocationUpdates(
                        provider,
                        LOCATION_UPDATE_INTERVAL_MS,
                        LOCATION_UPDATE_MIN_DISTANCE_METERS,
                        listener,
                        Looper.getMainLooper()
                    )
                }
                listening = true
                if (last == null && timeoutMillis != null) {
                    handler.postDelayed(timeoutRunnable, timeoutMillis)
                }
            } catch (_: SecurityException) {
                latestOnPermissionRevoked()
                if (emitNullWhenUnavailable) latestOnLocation(null)
                latestOnUnavailable()
            } catch (_: IllegalArgumentException) {
                latestOnUnavailable()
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
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            start()
        }
        onDispose {
            lifecycle.removeObserver(observer)
            stop()
        }
    }
}
