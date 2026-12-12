package com.example.travelgo.ui.routes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelgo.domain.DataRepository
import com.example.travelgo.domain.DirectionDetail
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
        val showIllustrativeSegments: Boolean = true
    ) : RouteDetailState
}

class RouteDetailViewModel(private val repository: DataRepository, private val routeId: Int?) : ViewModel() {
    private val mutableState = MutableStateFlow<RouteDetailState>(RouteDetailState.Loading)
    val state = mutableState.asStateFlow()

    init { load() }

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
                    else RouteDetailState.Ready(route, directions)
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
}
