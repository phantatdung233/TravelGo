package com.travelgo.app.feature.map.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.travelgo.app.core.designsystem.map.MapFocusOverlay
import com.travelgo.app.core.domain.DEFAULT_ADDRESS_DEBOUNCE_MS
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.DebouncedGeocoder
import com.travelgo.app.core.domain.FavoriteStopsRepository
import com.travelgo.app.core.domain.GeocodingProvider
import com.travelgo.app.core.domain.SearchIndex
import com.travelgo.app.core.domain.SimulatedBusTracker
import com.travelgo.app.core.domain.StationIndex
import com.travelgo.app.core.model.AddressSearchState
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.LocationPermissionState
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
import javax.inject.Inject

@HiltViewModel
class MapViewModel internal constructor(
    private val dataRepository: DataRepository,
    private val computeDispatcher: CoroutineDispatcher,
    private val favoriteStopsRepository: FavoriteStopsRepository? = null,
    geocodingProvider: GeocodingProvider? = null,
    addressDebounceMillis: Long = DEFAULT_ADDRESS_DEBOUNCE_MS,
    geocodeDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    @Inject
    constructor(
        dataRepository: DataRepository,
        favoriteStopsRepository: FavoriteStopsRepository,
        geocodingProvider: GeocodingProvider
    ) : this(
        dataRepository = dataRepository,
        computeDispatcher = Dispatchers.Default,
        favoriteStopsRepository = favoriteStopsRepository,
        geocodingProvider = geocodingProvider,
        addressDebounceMillis = DEFAULT_ADDRESS_DEBOUNCE_MS,
        geocodeDispatcher = Dispatchers.IO
    )

    private val mutableState = MutableStateFlow(MapUiState())
    val state = mutableState.asStateFlow()

    private var loadJob: Job? = null
    private val addressGeocoder: DebouncedGeocoder? = geocodingProvider?.let { provider ->
        DebouncedGeocoder(
            provider = provider,
            scope = viewModelScope,
            ioDispatcher = geocodeDispatcher,
            debounceMillis = addressDebounceMillis
        )
    }

    init {
        observeSavedStops()
        load()
    }

    private fun observeSavedStops() {
        val repo = favoriteStopsRepository ?: return
        viewModelScope.launch {
            try {
                repo.observeSavedStopIds().collect { ids ->
                    mutableState.update { it.copy(savedStopIds = ids) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    fun toggleSavedStop(stationId: Int) {
        val repo = favoriteStopsRepository ?: return
        viewModelScope.launch {
            try {
                repo.toggle(stationId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    fun load() {
        loadJob?.cancel()
        mutableState.update {
            it.copy(
                index = null,
                stationsFailed = false,
                searchIndex = null,
                busTracker = null
            )
        }
        loadJob = viewModelScope.launch {
            try {
                val data = dataRepository.loadBaseline()
                val (index, searchIdx, busTracker) = withContext(computeDispatcher) {
                    Triple(
                        StationIndex(data),
                        SearchIndex.from(data = data),
                        SimulatedBusTracker.from(data)
                    )
                }
                mutableState.update {
                    it.copy(
                        index = index,
                        stationsFailed = false,
                        searchIndex = searchIdx,
                        busTracker = busTracker
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableState.update {
                    it.copy(
                        index = null,
                        stationsFailed = true,
                        searchIndex = null,
                        busTracker = null
                    )
                }
            }
        }
    }

    fun selectStop(stopId: Int?) {
        mutableState.update { it.copy(selectedStopId = stopId, focusOverlay = null) }
    }

    fun showFocusOverlay(overlay: MapFocusOverlay) {
        mutableState.update { it.copy(focusOverlay = overlay) }
    }

    fun selectFocusOverlayLayer(index: Int) {
        mutableState.update { current ->
            val overlay = current.focusOverlay ?: return@update current
            if (index !in overlay.layers.indices) return@update current
            current.copy(focusOverlay = overlay.copy(activeLayerIndex = index))
        }
    }

    fun clearFocusOverlay() {
        mutableState.update { it.copy(focusOverlay = null) }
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

    fun updateSearchQuery(query: String) {
        val geocoder = addressGeocoder
        val initialAddressState = geocoder?.prepareSearch(query) ?: AddressSearchState.Idle
        mutableState.update {
            it.copy(
                searchQuery = query,
                addressSearchState = initialAddressState
            )
        }
        if (geocoder != null && initialAddressState == AddressSearchState.Loading) {
            geocoder.search(
                query = query,
                nearProvider = { mutableState.value.myLocation },
                emitInitialState = false
            ) { nextState ->
                if (mutableState.value.searchQuery == query) {
                    mutableState.update { it.copy(addressSearchState = nextState) }
                }
            }
        }
    }
}
