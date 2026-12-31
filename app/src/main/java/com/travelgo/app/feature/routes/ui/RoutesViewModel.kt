package com.travelgo.app.feature.routes.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.FavoriteRoutesRepository
import com.travelgo.app.core.model.OperatingHours
import com.travelgo.app.core.model.matchesWordPrefix
import com.travelgo.app.core.model.naturalCompare
import com.travelgo.app.core.model.normalizeQuery
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class RouteRow(
    val id: Int,
    val number: String,
    val name: String,
    val endpoints: String,
    val fareVnd: Int = 0,
    val operatingHours: OperatingHours = OperatingHours(0, 0),
    val saved: Boolean = false
) {
    private val code = normalizeQuery(number)
    private val normalizedName = normalizeQuery(name)
    private val normalizedEndpoints = normalizeQuery(endpoints)

    fun matches(query: String) = code.startsWith(query) ||
        matchesWordPrefix(normalizedName, query) || matchesWordPrefix(normalizedEndpoints, query)
}

data class RoutesUiState(
    val query: String = "",
    val rows: List<RouteRow> = emptyList(),
    val loading: Boolean = true,
    val error: Boolean = false,
    val totalCount: Int = 0
)

@HiltViewModel
class RoutesViewModel internal constructor(
    private val repository: DataRepository,
    private val favoriteRoutesRepository: FavoriteRoutesRepository?,
    private val computeDispatcher: CoroutineDispatcher
) : ViewModel() {

    @Inject
    constructor(
        repository: DataRepository,
        favoriteRoutesRepository: FavoriteRoutesRepository
    ) : this(
        repository = repository,
        favoriteRoutesRepository = favoriteRoutesRepository,
        computeDispatcher = Dispatchers.Default
    )

    private val mutableState = MutableStateFlow(RoutesUiState())
    val state = mutableState.asStateFlow()
    private var entries = emptyList<RouteRow>()
    private var savedIds = emptySet<Int>()

    init {
        observeSavedRoutes()
        load()
    }

    private fun observeSavedRoutes() {
        val repo = favoriteRoutesRepository ?: return
        viewModelScope.launch {
            try {
                repo.observeSavedRouteIds().collect { ids ->
                    savedIds = ids
                    entries = entries.map { row -> row.copy(saved = row.id in ids) }
                    val current = mutableState.value
                    mutableState.value = current.copy(
                        rows = matchingRows(current.query)
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    fun retry() {
        if (mutableState.value.error) load()
    }

    private fun load() {
        mutableState.value = mutableState.value.copy(loading = true, error = false)
        viewModelScope.launch {
            try {
                val data = repository.loadBaseline()
                val builtEntries = withContext(computeDispatcher) {
                    val stops = data.stops.associateBy { it.id }
                    val directions = data.directions.associateBy { it.id }
                    data.routes.map { route ->
                        val visits = directions[route.directionIds.firstOrNull()]?.visits.orEmpty()
                        val ends = listOfNotNull(
                            stops[visits.firstOrNull()?.stopId]?.name,
                            stops[visits.lastOrNull()?.stopId]?.name
                        ).joinToString(" → ")
                        RouteRow(
                            id = route.id,
                            number = route.routeNo,
                            name = route.name,
                            endpoints = ends,
                            fareVnd = route.fareVnd,
                            operatingHours = route.operatingHours,
                            saved = route.id in savedIds
                        )
                    }.sortedWith { a, b -> naturalCompare(a.number, b.number) }
                }
                entries = builtEntries.map { row -> row.copy(saved = row.id in savedIds) }
                val current = mutableState.value
                mutableState.value = current.copy(
                    rows = matchingRows(current.query),
                    loading = false,
                    error = false,
                    totalCount = entries.size
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableState.value = mutableState.value.copy(loading = false, error = true)
            }
        }
    }

    fun setQuery(input: String) {
        val current = mutableState.value
        mutableState.value = current.copy(
            query = input,
            rows = matchingRows(input)
        )
    }

    fun toggleSaved(routeId: Int) {
        val repo = favoriteRoutesRepository ?: return
        viewModelScope.launch {
            try {
                repo.toggle(routeId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    private fun matchingRows(input: String): List<RouteRow> {
        val key = normalizeQuery(input)
        return if (key.length < 2) entries else entries.filter { it.matches(key) }
    }
}
