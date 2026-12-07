package com.example.travelgo.ui.home

import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.ui.map.hasLocationPermission

@Composable
fun HomeRoute(
    onOpenMapTab: () -> Unit,
    onOpenRouteSearch: () -> Unit,
    onOpenFavorites: () -> Unit,
    model: HomeViewModel = viewModel()
) {
    val context = LocalContext.current
    val state by model.state.collectAsState()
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

    HomeScreen(state, onOpenMapTab, onOpenRouteSearch, onOpenFavorites, model::updateTileError)
}
