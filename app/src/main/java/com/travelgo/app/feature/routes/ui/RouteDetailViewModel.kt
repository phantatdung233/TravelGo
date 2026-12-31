package com.travelgo.app.feature.routes.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.FavoriteRoutesRepository
import com.travelgo.app.core.domain.SimulatedBusTracker
import com.travelgo.app.core.model.Route
import com.travelgo.app.feature.routes.domain.DirectionDetail
import com.travelgo.app.feature.routes.domain.detail
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

sealed interface RouteDetailState {
    data object Loading : RouteDetailState
    data object Empty : RouteDetailState
    data object Error : RouteDetailState
    data class Ready(
        val route: Route,
        val directions: List<DirectionDetail>,
        val selected: Int = 0,
        val isSaved: Boolean = false,
        val busTracker: SimulatedBusTracker? = null
    ) : RouteDetailState
}

private fun SavedStateHandle.extractRouteId(): Int? = when (val raw = get<Any?>("routeId")) {
    is Int -> raw
    is String -> raw.toIntOrNull()
    else -> null
}

@HiltViewModel
class RouteDetailViewModel internal constructor(
    private val repository: DataRepository,
    routeId: Int?,
    private val favoriteRoutesRepository: FavoriteRoutesRepository? = null,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    internal constructor(
        savedStateHandle: SavedStateHandle,
        repository: DataRepository,
        favoriteRoutesRepository: FavoriteRoutesRepository,
        computeDispatcher: CoroutineDispatcher
    ) : this(
        repository = repository,
        routeId = savedStateHandle.extractRouteId(),
        favoriteRoutesRepository = favoriteRoutesRepository,
        computeDispatcher = computeDispatcher
    )

    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        repository: DataRepository,
        favoriteRoutesRepository: FavoriteRoutesRepository
    ) : this(
        savedStateHandle = savedStateHandle,
        repository = repository,
        favoriteRoutesRepository = favoriteRoutesRepository,
        computeDispatcher = Dispatchers.Default
    )

    private val mutableState = MutableStateFlow<RouteDetailState>(RouteDetailState.Loading)
    val state = mutableState.asStateFlow()

    private val currentRouteId: Int? = routeId
    private var savedRoute: Boolean = false
    private var loadJob: Job? = null

    init {
        observeSaved()
        load()
    }

    private fun observeSaved() {
        val id = currentRouteId ?: return
        val repo = favoriteRoutesRepository ?: return
        viewModelScope.launch {
            try {
                repo.observeSavedRouteIds().collect { ids ->
                    savedRoute = id in ids
                    val ready = mutableState.value as? RouteDetailState.Ready
                    if (ready != null) {
                        mutableState.value = ready.copy(isSaved = savedRoute)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Giữ trạng thái chi tiết tuyến bình thường nếu không đọc được bookmark.
            }
        }
    }

    fun load() {
        loadJob?.cancel()
        val targetRouteId = currentRouteId
        mutableState.value = RouteDetailState.Loading
        loadJob = viewModelScope.launch {
            try {
                val data = repository.loadBaseline()
                val resolved = withContext(computeDispatcher) {
                    val route = data.routes.find { it.id == targetRouteId }
                    val stops = data.stops.associateBy { it.id }
                    val rawDirections = route?.directionIds.orEmpty()
                        .mapNotNull { id ->
                            data.directions.find { it.id == id && it.visits.isNotEmpty() }
                        }
                        .sortedBy { it.direction }
                    val directions = rawDirections.map { it.detail(stops) }
                    val busTracker = if (route != null && rawDirections.isNotEmpty()) {
                        SimulatedBusTracker.forRoute(route, rawDirections, stops)
                    } else {
                        null
                    }
                    Triple(route, directions, busTracker)
                }
                val (route, directions, busTracker) = resolved
                mutableState.value = if (route == null || directions.isEmpty()) {
                    RouteDetailState.Empty
                } else {
                    RouteDetailState.Ready(
                        route = route,
                        directions = directions,
                        isSaved = savedRoute,
                        busTracker = busTracker
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableState.value = RouteDetailState.Error
            }
        }
    }

    fun select(index: Int) {
        val ready = state.value as? RouteDetailState.Ready ?: return
        if (index in ready.directions.indices) mutableState.value = ready.copy(selected = index)
    }

    fun toggleSaved() {
        val id = currentRouteId ?: return
        val repo = favoriteRoutesRepository ?: return
        viewModelScope.launch {
            try {
                repo.toggle(id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Giữ nguyên trạng thái nếu ghi DB thất bại.
            }
        }
    }
}
