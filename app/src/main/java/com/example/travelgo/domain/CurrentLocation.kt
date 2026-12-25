package com.example.travelgo.domain

import com.example.travelgo.domain.model.LatLng

const val CURRENT_LOCATION_MAX_AGE_MS: Long = 5 * 60 * 1000L

data class LocationFix(
    val point: LatLng,
    val timestampMillis: Long
)

fun LocationFix.isFreshAt(
    nowMillis: Long,
    maxAgeMillis: Long = CURRENT_LOCATION_MAX_AGE_MS
): Boolean {
    if (timestampMillis < 0L) return false
    val age = nowMillis - timestampMillis
    return age in 0..maxAgeMillis
}

sealed interface LocationResult {
    data class Success(val fix: LocationFix) : LocationResult
    data object PermissionDenied : LocationResult
    data object Unavailable : LocationResult
}

interface CurrentLocationProvider {
    fun hasPermission(): Boolean
    fun lastKnownLocation(): LocationFix?
    suspend fun requestFreshLocation(): LocationResult
}
