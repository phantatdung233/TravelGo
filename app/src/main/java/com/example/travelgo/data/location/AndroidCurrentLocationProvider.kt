package com.example.travelgo.data.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.travelgo.domain.CurrentLocationProvider
import com.example.travelgo.domain.LocationFix
import com.example.travelgo.domain.LocationResult
import com.example.travelgo.domain.model.LatLng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

class AndroidCurrentLocationProvider(
    context: Context,
    private val timeoutMillis: Long = DEFAULT_TIMEOUT_MS
) : CurrentLocationProvider {
    private val appContext = context.applicationContext

    override fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

    override fun lastKnownLocation(): LocationFix? {
        if (!hasPermission()) return null
        val manager = appContext.getSystemService(LocationManager::class.java) ?: return null
        return try {
            val providers = supportedProviders(manager, enabledOnly = false)
            providers.mapNotNull(manager::getLastKnownLocation)
                .maxByOrNull { it.elapsedRealtimeNanos }
                ?.toLocationFix()
        } catch (_: SecurityException) {
            null
        }
    }

    override suspend fun requestFreshLocation(): LocationResult {
        if (!hasPermission()) return LocationResult.PermissionDenied
        val manager = appContext.getSystemService(LocationManager::class.java)
            ?: return LocationResult.Unavailable
        val providers = supportedProviders(manager, enabledOnly = true)
        if (providers.isEmpty()) return LocationResult.Unavailable

        return withContext(Dispatchers.Main.immediate) {
            val result = withTimeoutOrNull(timeoutMillis) {
                suspendCancellableCoroutine<LocationResult> { continuation ->
                    val listener = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            manager.removeUpdates(this)
                            if (continuation.isActive) {
                                continuation.resume(LocationResult.Success(location.toLocationFix()))
                            }
                        }

                        override fun onProviderEnabled(provider: String) = Unit
                        override fun onProviderDisabled(provider: String) = Unit

                        @Deprecated("Required on API 26")
                        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                    }

                    continuation.invokeOnCancellation {
                        manager.removeUpdates(listener)
                    }

                    try {
                        var registered = false
                        for (provider in providers) {
                            try {
                                manager.requestLocationUpdates(
                                    provider,
                                    0L,
                                    0f,
                                    listener,
                                    Looper.getMainLooper()
                                )
                                registered = true
                            } catch (_: IllegalArgumentException) {
                                // Bỏ qua provider không khả dụng trên thiết bị này.
                            }
                        }
                        if (!registered && continuation.isActive) {
                            continuation.resume(LocationResult.Unavailable)
                        }
                    } catch (_: SecurityException) {
                        manager.removeUpdates(listener)
                        if (continuation.isActive) {
                            continuation.resume(LocationResult.PermissionDenied)
                        }
                    }
                }
            }
            result ?: LocationResult.Unavailable
        }
    }

    private fun supportedProviders(manager: LocationManager, enabledOnly: Boolean): List<String> =
        manager.getProviders(enabledOnly).filter {
            it == LocationManager.GPS_PROVIDER || it == LocationManager.NETWORK_PROVIDER
        }

    private fun Location.toLocationFix(): LocationFix {
        val timestampMs = if (elapsedRealtimeNanos > 0L) {
            elapsedRealtimeNanos / 1_000_000L
        } else {
            -1L
        }
        return LocationFix(
            point = LatLng(latitude, longitude),
            timestampMillis = timestampMs
        )
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS: Long = 15_000L
    }
}
