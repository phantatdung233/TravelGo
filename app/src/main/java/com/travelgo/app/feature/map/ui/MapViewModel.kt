package com.travelgo.app.feature.map.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.SearchIndex
import com.travelgo.app.core.domain.StationIndex
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.LocationPermissionState
import com.travelgo.app.feature.map.domain.STATION_SEARCH_RADII
import com.travelgo.app.feature.map.domain.StationPreferencesStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

@HiltViewModel
class MapViewModel internal constructor(
    private val dataRepository: DataRepository,
    private val stationPreferencesStore: StationPreferencesStore,
    private val computeDispatcher: CoroutineDispatcher
) : ViewModel() {

    @Inject
    constructor(
        dataRepository: DataRepository,
        stationPreferencesStore: StationPreferencesStore
    ) : this(
        dataRepository = dataRepository,
        stationPreferencesStore = stationPreferencesStore,
        computeDispatcher = Dispatchers.Default
    )

    private val mutableState = MutableStateFlow(MapUiState())
    val state = mutableState.asStateFlow()

    private var loadJob: Job? = null

    init {
        load()
    }

    fun load() {
        loadJob?.cancel()
        mutableState.update {
            it.copy(
                index = null,
                radius = null,
                stationsFailed = false,
                saveFailed = false,
                searchIndex = null
            )
        }
        loadJob = viewModelScope.launch {
            try {
                val radius = stationPreferencesStore.readRadius()
                val data = dataRepository.loadBaseline()
                val (index, searchIdx) = withContext(computeDispatcher) {
                    StationIndex(data) to SearchIndex.from(data = data)
                }
                mutableState.update {
                    it.copy(
                        index = index,
                        radius = radius,
                        stationsFailed = false,
                        searchIndex = searchIdx
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableState.update {
                    it.copy(
                        index = null,
                        radius = null,
                        stationsFailed = true,
                        searchIndex = null
                    )
                }
            }
        }
    }

    fun selectStop(stopId: Int?) {
        mutableState.update { it.copy(selectedStopId = stopId) }
    }

    fun setRadius(radius: Int) {
        if (radius !in STATION_SEARCH_RADII) return
        viewModelScope.launch {
            try {
                stationPreferencesStore.saveRadius(radius)
                mutableState.update { it.copy(radius = radius, saveFailed = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: IOException) {
                mutableState.update { it.copy(saveFailed = true) }
            }
        }
    }

    fun updatePermission(permission: LocationPermissionState) {
        mutableState.update {
            if (permission == LocationPermissionState.Granted) {
                it.copy(
                    permission = permission,
                    locating = it.myLocation == null,
                    locationUnavailable = false
                )
            } else {
                it.copy(
                    permission = permission,
                    myLocation = null,
                    locating = false,
                    locationUnavailable = false
                )
            }
        }
    }

    fun updateLocation(point: LatLng) {
        mutableState.update {
            if (it.permission == LocationPermissionState.Granted) {
                it.copy(myLocation = point, locating = false, locationUnavailable = false)
            } else {
                it
            }
        }
    }

    fun locationUnavailable() {
        mutableState.update { it.copy(locating = false, locationUnavailable = it.myLocation == null) }
    }

    fun updateConnectivity(online: Boolean) {
        mutableState.update { it.copy(online = online, tileError = if (online) false else it.tileError) }
    }

    fun updateTileError(failed: Boolean) {
        mutableState.update { it.copy(tileError = failed) }
    }
}
