package com.example.travelgo.ui.stations

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelgo.TravelGoApplication
import com.example.travelgo.domain.*
import com.example.travelgo.domain.model.LatLng
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.IOException

private val Context.preferences by preferencesDataStore("stations")
private val radiusKey = intPreferencesKey("searchRadiusMeters")
val radii = listOf(100, 300, 500, 1000)

internal suspend fun readRadius(data: Flow<Preferences>): Int {
    val saved = try {
        data.first()[radiusKey]
    } catch (_: IOException) {
        null
    }
    return saved?.takeIf { it in radii } ?: 500
}

data class StationsState(
    val index: StationIndex? = null,
    val radius: Int? = null,
    val failed: Boolean = false,
    val saveFailed: Boolean = false,
    val selectedStopId: Int? = null,
    val searchIndex: SearchIndex? = null
) {
    fun resolveFocusedStop(center: LatLng?): NearbyStop? {
        val currentIndex = index ?: return null
        val explicit = selectedStopId?.let { currentIndex.stops[it] }
        if (explicit != null) {
            val meters = center?.let { haversineMeters(it, explicit.location) } ?: 0.0
            return NearbyStop(explicit, meters)
        }
        val anchor = center ?: return null
        return nearbyStops(currentIndex.stops.values, anchor, 5_000).firstOrNull()
    }
}

class StationsViewModel(app: Application) : AndroidViewModel(app) {
    private val store = app.preferences
    private val mutableState = MutableStateFlow(StationsState())
    val state = mutableState.asStateFlow()

    init { load() }

    fun load() {
        mutableState.value = StationsState()
        viewModelScope.launch {
            try {
                val radius = readRadius(store.data)
                val data = getApplication<TravelGoApplication>().dataRepository.loadBaseline()
                val (index, searchIdx) = withContext(Dispatchers.Default) {
                    StationIndex(data) to SearchIndex.from(data = data)
                }
                mutableState.value = StationsState(index = index, radius = radius, searchIndex = searchIdx)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableState.value = StationsState(failed = true)
            }
        }
    }

    fun selectStop(stopId: Int?) {
        mutableState.update { it.copy(selectedStopId = stopId) }
    }

    fun setRadius(radius: Int) {
        if (radius !in radii) return
        viewModelScope.launch {
            try {
                store.edit { it[radiusKey] = radius }
                mutableState.update { it.copy(radius = radius, saveFailed = false) }
            } catch (_: IOException) {
                mutableState.update { it.copy(saveFailed = true) }
            }
        }
    }
}
