package com.example.travelgo.domain

import com.example.travelgo.domain.model.LatLng

data class CameraBounds(
    val south: Double,
    val north: Double,
    val west: Double,
    val east: Double,
    val fixedZoom: Double? = null
) {
    val center: LatLng get() = LatLng((south + north) / 2, (west + east) / 2)
}

fun computeCameraBounds(points: List<LatLng>): CameraBounds? {
    if (points.isEmpty()) return null
    require(points.all {
        it.latitude.isFinite() && it.longitude.isFinite() &&
            it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0
    }) { "Map coordinates must be finite and within latitude/longitude ranges" }
    val south = points.minOf { it.latitude }
    val north = points.maxOf { it.latitude }
    val west = points.minOf { it.longitude }
    val east = points.maxOf { it.longitude }
    return CameraBounds(south, north, west, east, if (south == north && west == east) 16.0 else null)
}

enum class LocationPermissionState { Granted, Denied, PermanentlyDenied }

fun resolveLocationPermission(
    granted: Boolean,
    hasRequested: Boolean,
    shouldShowRationale: Boolean
): LocationPermissionState = when {
    granted -> LocationPermissionState.Granted
    hasRequested && !shouldShowRationale -> LocationPermissionState.PermanentlyDenied
    else -> LocationPermissionState.Denied
}
