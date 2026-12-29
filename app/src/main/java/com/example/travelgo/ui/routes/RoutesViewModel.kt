package com.example.travelgo.ui.routes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelgo.domain.DataRepository
import com.example.travelgo.domain.FavoriteRoutesRepository
import com.example.travelgo.domain.RouteFilter
import com.example.travelgo.domain.isSubsidized
import com.example.travelgo.domain.isVinBus
import com.example.travelgo.domain.matchesWordPrefix
import com.example.travelgo.domain.model.FareStatus
import com.example.travelgo.domain.model.OperatingHours
import com.example.travelgo.domain.model.RouteGroup
import com.example.travelgo.domain.naturalCompare
import com.example.travelgo.domain.normalizeQuery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class RouteRow(
    val id: Int,
    val number: String,
    val name: String,
    val endpoints: String,
    val special: Boolean,
    val fare: FareStatus = FareStatus.FareMissing,
    val operatingHours: OperatingHours = OperatingHours.RawText(""),
    val subsidized: Boolean = false,
    val vinBus: Boolean = false,
    val saved: Boolean = false
) {
    private val code = normalizeQuery(number)
    private val normalizedName = normalizeQuery(name)
    private val normalizedEndpoints = normalizeQuery(endpoints)

    fun matches(query: String) = code.startsWith(query) ||
        matchesWordPrefix(normalizedName, query) || matchesWordPrefix(normalizedEndpoints, query)

    fun matchesFilter(filter: RouteFilter): Boolean = when (filter) {
        RouteFilter.ALL -> true
        RouteFilter.SAVED -> saved
        RouteFilter.SUBSIDIZED -> subsidized
        RouteFilter.VINBUS -> vinBus
        RouteFilter.SPECIAL -> special
    }
}

data class RoutesUiState(
    val query: String = "",
    val rows: List<RouteRow> = emptyList(),
    val loading: Boolean = true,
    val error: Boolean = false,
    val filter: RouteFilter = RouteFilter.ALL,
    val totalCount: Int = 0,
    val savedRouteIds: Set<Int> = emptySet()
)

class RoutesViewModel(
    private val repository: DataRepository,
    private val favoriteRoutesRepository: FavoriteRoutesRepository? = null
) : ViewModel() {
    private val mutableState = MutableStateFlow(RoutesUiState())
    val state = mutableState.asStateFlow()
    private var all = emptyList<RouteRow>()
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
                    all = all.map { it.copy(saved = it.id in ids) }
                    val current = mutableState.value
                    mutableState.value = current.copy(
                        savedRouteIds = ids,
                        rows = filteredRows(current.query, current.filter)
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Giữ danh sách tuyến hoạt động bình thường nếu chưa đọc được tuyến đã lưu.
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
                val stops = data.stops.associateBy { it.id }
                val directions = data.directions.associateBy { it.id }
                all = data.routes.map { route ->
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
                        special = route.group == RouteGroup.SPECIAL,
                        fare = route.fare,
                        operatingHours = route.operatingHours,
                        subsidized = route.isSubsidized(),
                        vinBus = route.isVinBus(),
                        saved = route.id in savedIds
                    )
                }.sortedWith { a, b -> naturalCompare(a.number, b.number) }
                val current = mutableState.value
                mutableState.value = current.copy(
                    rows = filteredRows(current.query, current.filter),
                    loading = false,
                    error = false,
                    totalCount = all.size,
                    savedRouteIds = savedIds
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
            rows = filteredRows(input, current.filter)
        )
    }

    fun setFilter(filter: RouteFilter) {
        val current = mutableState.value
        mutableState.value = current.copy(
            filter = filter,
            rows = filteredRows(current.query, filter)
        )
    }

    fun clearFilters() {
        mutableState.value = mutableState.value.copy(
            query = "",
            filter = RouteFilter.ALL,
            rows = filteredRows("", RouteFilter.ALL)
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
                // Giữ nguyên trạng thái hiện tại nếu ghi DB thất bại.
            }
        }
    }

    private fun filteredRows(input: String, filter: RouteFilter): List<RouteRow> {
        val byCategory = all.filter { it.matchesFilter(filter) }
        val key = normalizeQuery(input)
        return if (key.length < 2) byCategory else byCategory.filter { it.matches(key) }
    }
}
