package com.travelgo.app.feature.map.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.travelgo.app.feature.map.domain.DEFAULT_STATION_SEARCH_RADIUS_METERS
import com.travelgo.app.feature.map.domain.STATION_SEARCH_RADII
import com.travelgo.app.feature.map.domain.StationPreferencesStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.io.IOException

private val Context.stationPreferences by preferencesDataStore("stations")
private val radiusKey = intPreferencesKey("searchRadiusMeters")

internal suspend fun readStationRadius(data: Flow<Preferences>): Int {
    val saved = try {
        data.first()[radiusKey]
    } catch (_: IOException) {
        null
    }
    return saved?.takeIf { it in STATION_SEARCH_RADII } ?: DEFAULT_STATION_SEARCH_RADIUS_METERS
}

class PreferencesStationPreferencesStore internal constructor(
    private val dataStore: DataStore<Preferences>
) : StationPreferencesStore {

    constructor(context: Context) : this(context.applicationContext.stationPreferences)

    override suspend fun readRadius(): Int = readStationRadius(dataStore.data)

    override suspend fun saveRadius(radius: Int) {
        if (radius !in STATION_SEARCH_RADII) return
        dataStore.edit { it[radiusKey] = radius }
    }
}
