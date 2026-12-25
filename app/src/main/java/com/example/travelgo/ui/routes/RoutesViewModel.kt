package com.example.travelgo.ui.routes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelgo.domain.*
import com.example.travelgo.domain.model.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class RouteRow(val id: Int, val number: String, val name: String, val endpoints: String, val special: Boolean) {
    private val code = normalizeQuery(number)
    private val normalizedName = normalizeQuery(name)
    private val normalizedEndpoints = normalizeQuery(endpoints)
    fun matches(query: String) = code.startsWith(query) ||
        matchesWordPrefix(normalizedName, query) || matchesWordPrefix(normalizedEndpoints, query)
}

data class RoutesUiState(val query: String = "", val rows: List<RouteRow> = emptyList(),
                         val loading: Boolean = true, val error: Boolean = false)

class RoutesViewModel(private val repository: DataRepository) : ViewModel() {
    private val mutableState = MutableStateFlow(RoutesUiState())
    val state = mutableState.asStateFlow()
    private var all = emptyList<RouteRow>()

    init { load() }

    fun retry() {
        if (mutableState.value.error) load()
    }

    private fun load() {
        mutableState.value = mutableState.value.copy(loading = true, error = false)
        viewModelScope.launch {
            try {
                val data = repository.loadBaseline()
                val stops = data.stops.associateBy { it.id }
                val directions = data.directions.associateBy { it.id }
                all = data.routes.map { route ->
                    val visits = directions[route.directionIds.firstOrNull()]?.visits.orEmpty()
                    val ends = listOfNotNull(stops[visits.firstOrNull()?.stopId]?.name,
                        stops[visits.lastOrNull()?.stopId]?.name).joinToString(" → ")
                    RouteRow(route.id, route.routeNo, route.name, ends, route.group == RouteGroup.SPECIAL)
                }.sortedWith { a, b -> naturalCompare(a.number, b.number) }
                val query = mutableState.value.query
                mutableState.value = RoutesUiState(query, filteredRows(query), loading = false)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableState.value = mutableState.value.copy(loading = false, error = true)
            }
        }
    }

    fun setQuery(input: String) {
        mutableState.value = mutableState.value.copy(query = input, rows = filteredRows(input))
    }

    private fun filteredRows(input: String): List<RouteRow> {
        val key = normalizeQuery(input)
        return if (key.length < 2) all else all.filter { it.matches(key) }
    }
}
