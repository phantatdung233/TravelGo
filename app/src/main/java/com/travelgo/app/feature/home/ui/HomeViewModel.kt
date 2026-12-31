package com.travelgo.app.feature.home.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.FavoriteRoutesRepository
import com.travelgo.app.core.domain.FavoriteSearchSource
import com.travelgo.app.core.domain.FavoriteStopsRepository
import com.travelgo.app.core.domain.GeocodingProvider
import com.travelgo.app.core.domain.GroupedSearchResults
import com.travelgo.app.core.domain.RouteSearchSource
import com.travelgo.app.core.domain.SearchHistoryRepository
import com.travelgo.app.core.domain.SearchIndex
import com.travelgo.app.core.domain.StationIndex
import com.travelgo.app.core.domain.StopSearchSource
import com.travelgo.app.core.domain.nearbyStops
import com.travelgo.app.core.model.AddressSearchState
import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.FavoritePlace
import com.travelgo.app.core.model.GEOCODE_MAX_RESULTS
import com.travelgo.app.core.model.GEOCODE_MIN_QUERY_LENGTH
import com.travelgo.app.core.model.GeocodeErrorKind
import com.travelgo.app.core.model.GeocodeResult
import com.travelgo.app.core.model.HCMC_CENTER
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.Route
import com.travelgo.app.core.model.SearchHistoryEntry
import com.travelgo.app.core.model.isVinBus
import com.travelgo.app.core.model.normalizeQuery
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
import javax.inject.Inject

const val DEFAULT_SEARCH_DEBOUNCE_MS = 200L
const val DEFAULT_ADDRESS_SEARCH_DEBOUNCE_MS = 500L

sealed interface UnifiedSearchUiState {
    data object Idle : UnifiedSearchUiState
    data class ShortQuery(val query: String) : UnifiedSearchUiState
    data class Loading(val query: String) : UnifiedSearchUiState
    data class Error(val query: String) : UnifiedSearchUiState
    data class Empty(val query: String) : UnifiedSearchUiState
    data class Success(val query: String, val results: GroupedSearchResults) : UnifiedSearchUiState
}

data class HomeNearestStop(
    val stationId: Int,
    val name: String,
    val distanceMeters: Double,
    val routeNumbers: List<String>
)

data class HomeSavedStop(
    val stationId: Int,
    val name: String,
    val address: String,
    val routeNumbers: List<String> = emptyList()
)

data class HomeSavedRoute(
    val routeId: Int,
    val routeNo: String,
    val name: String,
    val fareVnd: Int,
    val isVinBus: Boolean = false
)

data class HomeUiState(
    val initializing: Boolean = true,
    val location: LatLng? = null,
    val tileError: Boolean = false,
    val previewStopPoints: List<LatLng> = emptyList(),
    val recentSearches: List<SearchHistoryEntry> = emptyList(),
    val savedStops: List<HomeSavedStop> = emptyList(),
    val savedRoutes: List<HomeSavedRoute> = emptyList(),
    val nearestStop: HomeNearestStop? = null,
    val searchQuery: String = "",
    val searchState: UnifiedSearchUiState = UnifiedSearchUiState.Idle,
    val addressSearchState: AddressSearchState = AddressSearchState.Idle,
    val baselineLoading: Boolean = false,
    val baselineError: Boolean = false
) {
    val previewCenter: LatLng
        get() = location ?: HCMC_CENTER

    val hasRecentItems: Boolean
        get() = recentSearches.isNotEmpty() || savedStops.isNotEmpty() || savedRoutes.isNotEmpty()
}

@HiltViewModel
class HomeViewModel internal constructor(
    private val dataRepository: DataRepository? = null,
    searchHistoryRepository: SearchHistoryRepository? = null,
    favoriteStopsRepository: FavoriteStopsRepository? = null,
    favoriteRoutesRepository: FavoriteRoutesRepository? = null,
    private val geocodingProvider: GeocodingProvider? = null,
    private val debounceMillis: Long = DEFAULT_SEARCH_DEBOUNCE_MS,
    private val addressDebounceMillis: Long = DEFAULT_ADDRESS_SEARCH_DEBOUNCE_MS,
    private val searchDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val geocodeDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    @Inject
    constructor(
        dataRepository: DataRepository,
        searchHistoryRepository: SearchHistoryRepository,
        favoriteStopsRepository: FavoriteStopsRepository,
        favoriteRoutesRepository: FavoriteRoutesRepository,
        geocodingProvider: GeocodingProvider
    ) : this(
        dataRepository = dataRepository,
        searchHistoryRepository = searchHistoryRepository,
        favoriteStopsRepository = favoriteStopsRepository,
        favoriteRoutesRepository = favoriteRoutesRepository,
        geocodingProvider = geocodingProvider,
        debounceMillis = DEFAULT_SEARCH_DEBOUNCE_MS,
        addressDebounceMillis = DEFAULT_ADDRESS_SEARCH_DEBOUNCE_MS,
        searchDispatcher = Dispatchers.Default,
        geocodeDispatcher = Dispatchers.IO
    )

    private val mutableState = MutableStateFlow(
        HomeUiState(baselineLoading = dataRepository != null)
    )
    val state = mutableState.asStateFlow()

    private var baselineData: BaselineData? = null
    private var stationIndex: StationIndex? = null
    private var routesById: Map<Int, Route> = emptyMap()
    private var cachedRouteSource: RouteSearchSource? = null
    private var cachedStopSource: StopSearchSource? = null
    private var savedStopIds: Set<Int> = emptySet()
    private var savedRouteIds: Set<Int> = emptySet()
    private var searchIndex: SearchIndex = SearchIndex.from()
    private var searchJob: Job? = null
    private var addressSearchJob: Job? = null

    init {
        searchHistoryRepository?.let { repo ->
            viewModelScope.launch {
                try {
                    repo.observeRecent().collect { entries ->
                        mutableState.update {
                            it.copy(recentSearches = entries.take(MAX_RECENT_ITEMS))
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    mutableState.update { it.copy(recentSearches = emptyList()) }
                }
            }
        }
        favoriteStopsRepository?.let { repo ->
            viewModelScope.launch {
                try {
                    repo.observeSavedStopIds().collect { ids ->
                        savedStopIds = ids
                        rebuildFavoriteSearchSourceOnly()
                        mutableState.update { it.copy(savedStops = resolveSavedStops()) }
                        refreshActiveSearch()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    savedStopIds = emptySet()
                    rebuildFavoriteSearchSourceOnly()
                    mutableState.update { it.copy(savedStops = emptyList()) }
                }
            }
        }
        favoriteRoutesRepository?.let { repo ->
            viewModelScope.launch {
                try {
                    repo.observeSavedRouteIds().collect { ids ->
                        savedRouteIds = ids
                        mutableState.update { it.copy(savedRoutes = resolveSavedRoutes()) }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    savedRouteIds = emptySet()
                    mutableState.update { it.copy(savedRoutes = emptyList()) }
                }
            }
        }
        if (dataRepository != null) {
            loadBaseline()
        }
    }

    fun retryBaselineLoad() {
        if (dataRepository != null) {
            loadBaseline()
        }
    }

    private fun loadBaseline() {
        val repo = dataRepository ?: return
        mutableState.update { it.copy(baselineLoading = true, baselineError = false) }
        viewModelScope.launch {
            try {
                val data = repo.loadBaseline()
                val built = withContext(searchDispatcher) {
                    val stations = StationIndex(data)
                    val routeSource = RouteSearchSource(data)
                    val stopSource = StopSearchSource(data.stops)
                    val routesMap = data.routes.associateBy { it.id }
                    Triple(stations, routeSource to stopSource, routesMap)
                }
                baselineData = data
                stationIndex = built.first
                cachedRouteSource = built.second.first
                cachedStopSource = built.second.second
                routesById = built.third
                rebuildFavoriteSearchSourceOnly()
                val currentLocation = mutableState.value.location
                val center = currentLocation ?: HCMC_CENTER
                val nearest = computeNearestStop(currentLocation)
                val previewPoints = computePreviewStopPoints(center)
                mutableState.update {
                    it.copy(
                        baselineLoading = false,
                        baselineError = false,
                        nearestStop = nearest,
                        previewStopPoints = previewPoints,
                        savedStops = resolveSavedStops(),
                        savedRoutes = resolveSavedRoutes()
                    )
                }
                refreshActiveSearch()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableState.update { it.copy(baselineLoading = false, baselineError = true) }
                refreshActiveSearch()
            }
        }
    }

    fun updateLocation(location: LatLng?) {
        val center = location ?: HCMC_CENTER
        val nearest = computeNearestStop(location)
        val previewPoints = computePreviewStopPoints(center)
        mutableState.update {
            it.copy(
                initializing = false,
                location = location,
                nearestStop = nearest,
                previewStopPoints = previewPoints
            )
        }
    }

    private fun computeNearestStop(location: LatLng?): HomeNearestStop? {
        val center = location ?: return null
        val index = stationIndex ?: return null
        val nearest = nearbyStops(index.stops.values, center, NEAREST_STOP_RADIUS_METERS).firstOrNull()
            ?: return null
        val routeNumbers = index.services(nearest.stop.id).map { it.route.routeNo }
        return HomeNearestStop(
            stationId = nearest.stop.id,
            name = nearest.stop.name,
            distanceMeters = nearest.meters,
            routeNumbers = routeNumbers
        )
    }

    private fun computePreviewStopPoints(center: LatLng): List<LatLng> {
        val index = stationIndex ?: return emptyList()
        return nearbyStops(index.stops.values, center, PREVIEW_STOPS_RADIUS_METERS)
            .take(MAX_PREVIEW_STOPS)
            .map { it.stop.location }
    }

    fun updateTileError(failed: Boolean) {
        mutableState.update { it.copy(tileError = failed) }
    }

    fun updateSearchQuery(query: String) {
        searchJob?.cancel()
        addressSearchJob?.cancel()
        val displayQuery = query.trim()
        val normalized = normalizeQuery(query)
        when {
            normalized.isEmpty() -> {
                mutableState.update {
                    it.copy(
                        searchQuery = query,
                        searchState = UnifiedSearchUiState.Idle,
                        addressSearchState = AddressSearchState.Idle
                    )
                }
            }
            normalized.length < SearchIndex.MIN_QUERY_LENGTH -> {
                mutableState.update {
                    it.copy(
                        searchQuery = query,
                        searchState = UnifiedSearchUiState.ShortQuery(displayQuery),
                        addressSearchState = AddressSearchState.Idle
                    )
                }
            }
            else -> {
                val shouldGeocode = geocodingProvider != null &&
                    displayQuery.length >= GEOCODE_MIN_QUERY_LENGTH
                mutableState.update {
                    it.copy(
                        searchQuery = query,
                        searchState = UnifiedSearchUiState.Loading(displayQuery),
                        addressSearchState = if (shouldGeocode) {
                            AddressSearchState.Loading
                        } else {
                            AddressSearchState.Idle
                        }
                    )
                }
                scheduleSearch(rawQuery = query, displayQuery = displayQuery, applyDebounce = true)
                if (shouldGeocode) {
                    scheduleAddressSearch(rawQuery = query, displayQuery = displayQuery)
                }
            }
        }
    }

    private fun scheduleAddressSearch(rawQuery: String, displayQuery: String) {
        val provider = geocodingProvider ?: return
        addressSearchJob = viewModelScope.launch {
            if (addressDebounceMillis > 0L) {
                delay(addressDebounceMillis)
            }
            ensureActive()
            if (mutableState.value.searchQuery != rawQuery) return@launch

            val near = mutableState.value.location
            val result = try {
                withContext(geocodeDispatcher) {
                    provider.search(displayQuery, near)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                GeocodeResult.Error(GeocodeErrorKind.Network)
            }

            ensureActive()
            if (mutableState.value.searchQuery != rawQuery) return@launch

            val nextAddressState = when (result) {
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
            mutableState.update { it.copy(addressSearchState = nextAddressState) }
        }
    }

    fun clearSearch() {
        updateSearchQuery("")
    }

    private fun resolveSavedStops(): List<HomeSavedStop> {
        val index = stationIndex ?: return emptyList()
        return savedStopIds.mapNotNull { id ->
            val stop = index.stops[id] ?: return@mapNotNull null
            HomeSavedStop(
                stationId = stop.id,
                name = stop.name,
                address = stop.address,
                routeNumbers = index.services(stop.id).map { it.route.routeNo }
            )
        }.take(MAX_RECENT_ITEMS)
    }

    private fun resolveSavedRoutes(): List<HomeSavedRoute> =
        savedRouteIds.mapNotNull { id -> routesById[id] }
            .take(MAX_RECENT_ITEMS)
            .map { route ->
                HomeSavedRoute(
                    routeId = route.id,
                    routeNo = route.routeNo,
                    name = route.name,
                    fareVnd = route.fareVnd,
                    isVinBus = route.isVinBus()
                )
            }

    private fun savedStopsAsFavoritePlaces(): List<FavoritePlace> {
        val index = stationIndex ?: return emptyList()
        return savedStopIds.mapNotNull { id ->
            val stop = index.stops[id] ?: return@mapNotNull null
            FavoritePlace(
                id = stop.id.toLong(),
                name = stop.name,
                label = null,
                group = null,
                lat = stop.location.latitude,
                lng = stop.location.longitude,
                createdAt = 0L
            )
        }
    }

    private fun rebuildFavoriteSearchSourceOnly() {
        val favorites = savedStopsAsFavoritePlaces()
        searchIndex = SearchIndex(
            sources = buildList {
                cachedRouteSource?.let(::add)
                cachedStopSource?.let(::add)
                if (favorites.isNotEmpty()) {
                    add(FavoriteSearchSource(favorites))
                }
            }
        )
    }

    private fun refreshActiveSearch() {
        val currentQuery = mutableState.value.searchQuery
        val normalized = normalizeQuery(currentQuery)
        if (normalized.length < SearchIndex.MIN_QUERY_LENGTH) return
        searchJob?.cancel()
        scheduleSearch(
            rawQuery = currentQuery,
            displayQuery = currentQuery.trim(),
            applyDebounce = false
        )
    }

    private fun scheduleSearch(
        rawQuery: String,
        displayQuery: String,
        applyDebounce: Boolean
    ) {
        val indexSnapshot = searchIndex
        searchJob = viewModelScope.launch {
            if (applyDebounce && debounceMillis > 0L) {
                delay(debounceMillis)
            }
            ensureActive()

            val currentSnapshot = mutableState.value
            if (currentSnapshot.searchQuery != rawQuery) return@launch

            if (currentSnapshot.baselineError && baselineData == null) {
                mutableState.update {
                    it.copy(searchState = UnifiedSearchUiState.Error(displayQuery))
                }
                return@launch
            }
            if (currentSnapshot.baselineLoading && baselineData == null) {
                mutableState.update {
                    it.copy(searchState = UnifiedSearchUiState.Loading(displayQuery))
                }
                return@launch
            }

            val results = withContext(searchDispatcher) {
                indexSnapshot.search(rawQuery)
            }
            ensureActive()

            if (mutableState.value.searchQuery != rawQuery) return@launch

            val nextState = if (results.isEmpty) {
                UnifiedSearchUiState.Empty(displayQuery)
            } else {
                UnifiedSearchUiState.Success(displayQuery, results)
            }
            mutableState.update { it.copy(searchState = nextState) }
        }
    }

    companion object {
        private const val NEAREST_STOP_RADIUS_METERS = 5_000
        private const val PREVIEW_STOPS_RADIUS_METERS = 1_500
        private const val MAX_PREVIEW_STOPS = 20
        private const val MAX_RECENT_ITEMS = 3
    }
}
