package com.travelgo.app.feature.map.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.travelgo.app.core.designsystem.map.MapFocusOverlay
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.FavoriteStopsRepository
import com.travelgo.app.core.domain.GeocodingProvider
import com.travelgo.app.core.domain.SearchIndex
import com.travelgo.app.core.domain.SimulatedBusTracker
import com.travelgo.app.core.domain.StationIndex
import com.travelgo.app.core.model.AddressSearchState
import com.travelgo.app.core.model.GEOCODE_MAX_RESULTS
import com.travelgo.app.core.model.GEOCODE_MIN_QUERY_LENGTH
import com.travelgo.app.core.model.GeocodeErrorKind
import com.travelgo.app.core.model.GeocodeResult
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.LocationPermissionState
import com.travelgo.app.feature.map.domain.STATION_SEARCH_RADII
import com.travelgo.app.feature.map.domain.StationPreferencesStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

const val DEFAULT_MAP_ADDRESS_DEBOUNCE_MS = 500L

@HiltViewModel
class MapViewModel internal constructor(
    private val dataRepository: DataRepository,
    private val stationPreferencesStore: StationPreferencesStore,
    private val computeDispatcher: CoroutineDispatcher,
    private val favoriteStopsRepository: FavoriteStopsRepository? = null,
    private val geocodingProvider: GeocodingProvider? = null,
    private val addressDebounceMillis: Long = DEFAULT_MAP_ADDRESS_DEBOUNCE_MS,
    private val geocodeDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    @Inject
    constructor(
        dataRepository: DataRepository,
        stationPreferencesStore: StationPreferencesStore,
        favoriteStopsRepository: FavoriteStopsRepository,
        geocodingProvider: GeocodingProvider
    ) : this(
        dataRepository = dataRepository,
        stationPreferencesStore = stationPreferencesStore,
        computeDispatcher = Dispatchers.Default,
        favoriteStopsRepository = favoriteStopsRepository,
        geocodingProvider = geocodingProvider,
        addressDebounceMillis = DEFAULT_MAP_ADDRESS_DEBOUNCE_MS,
        geocodeDispatcher = Dispatchers.IO
    )

    private val mutableState = MutableStateFlow(MapUiState())
    val state = mutableState.asStateFlow()

    private var loadJob: Job? = null
    private var addressSearchJob: Job? = null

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
                // Giữ bản đồ hoạt động bình thường nếu chưa đọc được danh sách trạm yêu thích.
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
                // Bỏ qua nếu ghi DB thất bại.
            }
        }
    }

    fun load() {
        loadJob?.cancel()
        mutableState.update {
            it.copy(
                index = null,
                radius = null,
                stationsFailed = false,
                saveFailed = false,
                searchIndex = null,
                busTracker = null
            )
        }
        loadJob = viewModelScope.launch {
            try {
                val radius = stationPreferencesStore.readRadius()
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
                        radius = radius,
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
                        radius = null,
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

    fun updateSearchQuery(query: String) {
        addressSearchJob?.cancel()
        val trimmed = query.trim()
        val provider = geocodingProvider
        if (provider == null || trimmed.length < GEOCODE_MIN_QUERY_LENGTH) {
            mutableState.update {
                it.copy(
                    searchQuery = query,
                    addressSearchState = AddressSearchState.Idle
                )
            }
            return
        }
        mutableState.update {
            it.copy(
                searchQuery = query,
                addressSearchState = AddressSearchState.Loading
            )
        }
        addressSearchJob = viewModelScope.launch {
            if (addressDebounceMillis > 0L) {
                delay(addressDebounceMillis)
            }
            ensureActive()
            if (mutableState.value.searchQuery != query) return@launch

            val near = mutableState.value.myLocation
            val result = try {
                withContext(geocodeDispatcher) {
                    provider.search(trimmed, near)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                GeocodeResult.Error(GeocodeErrorKind.Network)
            }

            ensureActive()
            if (mutableState.value.searchQuery != query) return@launch

            val nextState = when (result) {
                is GeocodeResult.Ok -> {
                    val capped = result.items
                        .filterNot { it.outOfServiceArea }
                        .take(GEOCODE_MAX_RESULTS)
                    if (capped.isEmpty()) AddressSearchState.Empty
                    else AddressSearchState.Success(capped)
                }
                GeocodeResult.Empty -> AddressSearchState.Empty
                is GeocodeResult.Error -> AddressSearchState.Error(result.kind)
            }
            mutableState.update { it.copy(addressSearchState = nextState) }
        }
    }
}
