package com.travelgo.app.core.location

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.provider.Settings

const val LOCATION_UPDATE_INTERVAL_MS: Long = 5_000L
const val LOCATION_UPDATE_MIN_DISTANCE_METERS: Float = 10f
const val LOCATION_FIX_TIMEOUT_MS: Long = 15_000L
const val MAP_PERMISSION_PREFS: String = "map-permission"
const val KEY_LOCATION_PERMISSION_REQUESTED: String = "requested"

val LOCATION_PERMISSIONS: Array<String> = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION
)

fun Context.openAppDetailsSettings() {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:$packageName")
    )
    if (this !is Activity) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    startActivity(intent)
}

internal fun LocationManager.supportedLocationProviders(enabledOnly: Boolean = false): List<String> =
    getProviders(enabledOnly).filter {
        it == LocationManager.GPS_PROVIDER || it == LocationManager.NETWORK_PROVIDER
    }

internal fun LocationManager.bestLastKnownLocation(): Location? =
    supportedLocationProviders(enabledOnly = false)
        .mapNotNull(::getLastKnownLocation)
        .maxByOrNull { it.elapsedRealtimeNanos }
