package com.example.travelgo.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelgo.domain.DataRepository
import com.example.travelgo.domain.FavoritePlace
import com.example.travelgo.domain.FavoritesRepository
import com.example.travelgo.domain.GroupedSearchResults
import com.example.travelgo.domain.SearchIndex
import com.example.travelgo.domain.StationIndex
import com.example.travelgo.domain.commutePair
import com.example.travelgo.domain.model.BaselineData
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.domain.nearbyStops
import com.example.travelgo.domain.normalizeQuery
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

const val DEFAULT_SEARCH_DEBOUNCE_MS = 200L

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

data class HomeUiState(
    val initializing: Boolean = true,
    val location: LatLng? = null,
    val tileError: Boolean = false,
    val commutePair: Pair<FavoritePlace, FavoritePlace>? = null,
    val nearestStop: HomeNearestStop? = null,
    val searchQuery: String = "",
    val searchState: UnifiedSearchUiState = UnifiedSearchUiState.Idle,
    val baselineLoading: Boolean = false,
    val baselineError: Boolean = false
) {
    val previewCenter: LatLng
        get() = location ?: LatLng(10.7769, 106.7009)
}

class HomeViewModel(
    favoritesRepository: FavoritesRepository? = null,
    private val dataRepository: DataRepository? = null,
    private val debounceMillis: Long = DEFAULT_SEARCH_DEBOUNCE_MS,
    private val searchDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {
    private val mutableState = MutableStateFlow(
        HomeUiState(baselineLoading = dataRepository != null)
    )
    val state = mutableState.asStateFlow()

    private var baselineData: BaselineData? = null
    private var stationIndex: StationIndex? = null
    private var favoritesList: List<FavoritePlace> = emptyList()
    private var searchIndex: SearchIndex = SearchIndex.from()
    private var searchJob: Job? = null

    init {
        favoritesRepository?.let { repo ->
            viewModelScope.launch {
                try {
                    repo.observeAll().collect { places ->
                        updateFavorites(places)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Nếu đọc yêu thích thất bại, ẩn cặp chip lộ trình quen thuộc thay vì crash trang chính.
                    favoritesList = emptyList()
                    rebuildIndex()
                    mutableState.update { it.copy(commutePair = null) }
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
                baselineData = data
                val (builtStations, builtSearch) = withContext(searchDispatcher) {
                    StationIndex(data) to SearchIndex.from(data = data, favorites = favoritesList)
                }
                stationIndex = builtStations
                searchIndex = builtSearch
                val nearest = computeNearestStop(mutableState.value.location)
                mutableState.update {
                    it.copy(
                        baselineLoading = false,
                        baselineError = false,
                        nearestStop = nearest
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
        val nearest = computeNearestStop(location)
        mutableState.update {
            it.copy(
                initializing = false,
                location = location,
                nearestStop = nearest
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

    companion object {
        private const val NEAREST_STOP_RADIUS_METERS = 5_000
    }

    fun updateTileError(failed: Boolean) {
        mutableState.update { it.copy(tileError = failed) }
    }

    fun updateFavorites(places: List<FavoritePlace>) {
        favoritesList = places
        rebuildIndex()
        mutableState.update { it.copy(commutePair = commutePair(places)) }
        refreshActiveSearch()
    }

    fun updateSearchQuery(query: String) {
        searchJob?.cancel()
        val displayQuery = query.trim()
        val normalized = normalizeQuery(query)
        when {
            normalized.isEmpty() -> {
                mutableState.update {
                    it.copy(searchQuery = query, searchState = UnifiedSearchUiState.Idle)
                }
            }
            normalized.length < SearchIndex.MIN_QUERY_LENGTH -> {
                mutableState.update {
                    it.copy(
                        searchQuery = query,
                        searchState = UnifiedSearchUiState.ShortQuery(displayQuery)
                    )
                }
            }
            else -> {
                mutableState.update {
                    it.copy(
                        searchQuery = query,
                        searchState = UnifiedSearchUiState.Loading(displayQuery)
                    )
                }
                scheduleSearch(rawQuery = query, displayQuery = displayQuery, applyDebounce = true)
            }
        }
    }

    fun clearSearch() {
        updateSearchQuery("")
    }

    private fun rebuildIndex() {
        searchIndex = SearchIndex.from(data = baselineData, favorites = favoritesList)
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
}
