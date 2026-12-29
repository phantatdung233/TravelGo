package com.example.travelgo.ui.routes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelgo.domain.DataRepository
import com.example.travelgo.domain.DirectionDetail
import com.example.travelgo.domain.FavoriteRoutesRepository
import com.example.travelgo.domain.detail
import com.example.travelgo.domain.model.Route
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface RouteDetailState {
    data object Loading : RouteDetailState
    data object Empty : RouteDetailState
    data object Error : RouteDetailState
    data class Ready(
        val route: Route,
        val directions: List<DirectionDetail>,
        val selected: Int = 0,
        val showIllustrativeSegments: Boolean = true,
        val isSaved: Boolean = false
    ) : RouteDetailState
}

class RouteDetailViewModel(
    private val repository: DataRepository,
    private val routeId: Int?,
    private val favoriteRoutesRepository: FavoriteRoutesRepository? = null
) : ViewModel() {
    private val mutableState = MutableStateFlow<RouteDetailState>(RouteDetailState.Loading)
    val state = mutableState.asStateFlow()
    private var savedRoute: Boolean = false

    init {
        observeSaved()
        load()
    }

    private fun observeSaved() {
        val id = routeId ?: return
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
        mutableState.value = RouteDetailState.Loading
        viewModelScope.launch {
            try {
                val data = repository.loadBaseline()
                val route = data.routes.find { it.id == routeId }
                val stops = data.stops.associateBy { it.id }
                val directions = route?.directionIds.orEmpty().mapNotNull { id ->
                    data.directions.find { it.id == id && it.visits.isNotEmpty() }?.detail(stops)
                }
                mutableState.value = if (route == null || directions.isEmpty()) RouteDetailState.Empty
                else RouteDetailState.Ready(
                    route = route,
                    directions = directions,
                    isSaved = savedRoute
                )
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

    fun showIllustrations(show: Boolean) {
        val ready = state.value as? RouteDetailState.Ready ?: return
        mutableState.value = ready.copy(showIllustrativeSegments = show)
    }

    fun toggleSaved() {
        val id = routeId ?: return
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
