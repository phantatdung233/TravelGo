package com.travelgo.app.feature.map.domain

val STATION_SEARCH_RADII: List<Int> = listOf(100, 300, 500, 1000)

const val DEFAULT_STATION_SEARCH_RADIUS_METERS: Int = 500

interface StationPreferencesStore {
    suspend fun readRadius(): Int
    suspend fun saveRadius(radius: Int)
}
