package com.travelgo.app.feature.favorites.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.FavoriteRoutesRepository
import com.travelgo.app.core.domain.FavoriteStopsRepository
import com.travelgo.app.core.domain.StationIndex
import com.travelgo.app.core.model.OperatingHours
import com.travelgo.app.core.model.Route
import com.travelgo.app.core.model.matchesWordPrefix
import com.travelgo.app.core.model.naturalCompare
import com.travelgo.app.core.model.normalizeQuery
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

data class SavedStopSummary(
    val stationId: Int,
    val name: String,
    val address: String,
    val routeNumbers: List<String> = emptyList()
)

data class SavedRouteSummary(
    val routeId: Int,
    val routeNo: String,
    val name: String,
    val fareVnd: Int,
    val operatingHours: OperatingHours
)

data class FavoritesScreenState(
    val loading: Boolean = true,
    val errorMessage: String? = null,
    val actionError: String? = null,
    val query: String = "",
    val savedStops: List<SavedStopSummary> = emptyList(),
    val savedRoutes: List<SavedRouteSummary> = emptyList(),
    val filteredStops: List<SavedStopSummary> = savedStops,
    val filteredRoutes: List<SavedRouteSummary> = savedRoutes
)

internal fun filterSavedStops(
    stops: List<SavedStopSummary>,
    query: String
): List<SavedStopSummary> {
    val normalizedKey = normalizeQuery(query)
    if (normalizedKey.isEmpty()) return stops
    return stops.filter { stop ->
        val normName = normalizeQuery(stop.name)
        val normAddress = normalizeQuery(stop.address)
        matchesWordPrefix(normName, normalizedKey) ||
            normName.contains(normalizedKey) ||
            normAddress.contains(normalizedKey) ||
            stop.routeNumbers.any { no -> normalizeQuery(no).startsWith(normalizedKey) }
    }
}

internal fun filterSavedRoutes(
    routes: List<SavedRouteSummary>,
    query: String
): List<SavedRouteSummary> {
    val normalizedKey = normalizeQuery(query)
    if (normalizedKey.isEmpty()) return routes
    return routes.filter { route ->
        val normNo = normalizeQuery(route.routeNo)
        val normName = normalizeQuery(route.name)
        normNo.startsWith(normalizedKey) ||
            matchesWordPrefix(normName, normalizedKey) ||
            normName.contains(normalizedKey)
    }
}

@HiltViewModel
class FavoritesViewModel internal constructor(
    private val favoriteStopsRepository: FavoriteStopsRepository,
    private val favoriteRoutesRepository: FavoriteRoutesRepository,
    private val dataRepository: DataRepository,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    @Inject
    constructor(
        favoriteStopsRepository: FavoriteStopsRepository,
        favoriteRoutesRepository: FavoriteRoutesRepository,
        dataRepository: DataRepository
    ) : this(
        favoriteStopsRepository = favoriteStopsRepository,
        favoriteRoutesRepository = favoriteRoutesRepository,
        dataRepository = dataRepository,
        computeDispatcher = Dispatchers.Default
    )

    private val mutableState = MutableStateFlow(FavoritesScreenState())
    val state = mutableState.asStateFlow()

    private var baselineJob: Job? = null
    private var stopsJob: Job? = null
    private var routesJob: Job? = null

    private var stationIndex: StationIndex? = null
    private var routesById: Map<Int, Route> = emptyMap()
    private var savedStopIds: Set<Int> = emptySet()
    private var savedRouteIds: Set<Int> = emptySet()
    private var baselineLoaded = false
    private var stopsObserved = false
    private var routesObserved = false
    private var baselineError: String? = null
    private var stopsError: String? = null
    private var routesError: String? = null

    init {
        loadAll()
    }

    fun retry() {
        loadAll()
    }

    private fun loadAll() {
        baselineLoaded = false
        stopsObserved = false
        routesObserved = false
        baselineError = null
        stopsError = null
        routesError = null
        mutableState.update { it.copy(loading = true, errorMessage = null) }
        loadBaseline()
        observeSavedStops()
        observeSavedRoutes()
    }

    private fun loadBaseline() {
        baselineJob?.cancel()
        baselineJob = viewModelScope.launch {
            try {
                val data = dataRepository.loadBaseline()
                val (index, routesMap) = withContext(computeDispatcher) {
                    StationIndex(data) to data.routes.associateBy { it.id }
                }
                stationIndex = index
                routesById = routesMap
                baselineLoaded = true
                baselineError = null
                publish()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                baselineError = "Không tải được dữ liệu yêu thích."
                publish()
            }
        }
    }

    private fun observeSavedStops() {
        stopsJob?.cancel()
        stopsJob = viewModelScope.launch {
            try {
                favoriteStopsRepository.observeSavedStopIds().collect { ids ->
                    savedStopIds = ids
                    stopsObserved = true
                    stopsError = null
                    publish()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                stopsError = "Không đọc được danh sách trạm yêu thích."
                publish()
            }
        }
    }

    private fun observeSavedRoutes() {
        routesJob?.cancel()
        routesJob = viewModelScope.launch {
            try {
                favoriteRoutesRepository.observeSavedRouteIds().collect { ids ->
                    savedRouteIds = ids
                    routesObserved = true
                    routesError = null
                    publish()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                routesError = "Không đọc được danh sách tuyến yêu thích."
                publish()
            }
        }
    }

    private fun publish() {
        val combinedError = baselineError ?: stopsError ?: routesError
        val index = stationIndex
        val stopSummaries = if (index != null) {
            savedStopIds.mapNotNull { id ->
                val stop = index.stops[id] ?: return@mapNotNull null
                SavedStopSummary(
                    stationId = stop.id,
                    name = stop.name,
                    address = stop.address,
                    routeNumbers = index.services(stop.id).map { it.route.routeNo }
                )
            }
        } else {
            emptyList()
        }
        val routeSummaries = savedRouteIds.mapNotNull { id -> routesById[id] }
            .sortedWith { a, b -> naturalCompare(a.routeNo, b.routeNo) }
            .map { route ->
                SavedRouteSummary(
                    routeId = route.id,
                    routeNo = route.routeNo,
                    name = route.name,
                    fareVnd = route.fareVnd,
                    operatingHours = route.operatingHours
                )
            }
        val stillLoading = combinedError == null && (!baselineLoaded || (!stopsObserved && !routesObserved))
        mutableState.update { current ->
            current.copy(
                loading = stillLoading,
                errorMessage = combinedError,
                savedStops = stopSummaries,
                savedRoutes = routeSummaries,
                filteredStops = filterSavedStops(stopSummaries, current.query),
                filteredRoutes = filterSavedRoutes(routeSummaries, current.query)
            )
        }
    }

    fun toggleSavedStop(stationId: Int) {
        viewModelScope.launch {
            try {
                favoriteStopsRepository.toggle(stationId)
                mutableState.update { it.copy(actionError = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableState.update { it.copy(actionError = "Không cập nhật được trạm yêu thích.") }
            }
        }
    }

    fun toggleSavedRoute(routeId: Int) {
        viewModelScope.launch {
            try {
                favoriteRoutesRepository.toggle(routeId)
                mutableState.update { it.copy(actionError = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableState.update { it.copy(actionError = "Không cập nhật được tuyến yêu thích.") }
            }
        }
    }

    fun setQuery(input: String) {
        mutableState.update { current ->
            current.copy(
                query = input,
                filteredStops = filterSavedStops(current.savedStops, input),
                filteredRoutes = filterSavedRoutes(current.savedRoutes, input)
            )
        }
    }

    fun clearActionError() {
        mutableState.update { it.copy(actionError = null) }
    }
}
