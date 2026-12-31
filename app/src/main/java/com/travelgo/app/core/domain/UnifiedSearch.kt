package com.travelgo.app.core.domain

import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.FavoritePlace
import com.travelgo.app.core.model.Route
import com.travelgo.app.core.model.Stop
import com.travelgo.app.core.model.matchesWordPrefix
import com.travelgo.app.core.model.naturalCompare
import com.travelgo.app.core.model.normalizeQuery

sealed interface SearchResult {
    data class RouteResult(
        val routeId: Int,
        val routeNo: String,
        val name: String,
        val endpoints: String
    ) : SearchResult

    data class StopResult(
        val stationId: Int,
        val name: String,
        val address: String
    ) : SearchResult

    data class FavoriteResult(
        val placeId: Long,
        val name: String,
        val label: String?,
        val group: String?,
        val lat: Double,
        val lng: Double
    ) : SearchResult
}

interface SearchSource {
    /**
     * Nhận [normalizedQuery] đã được chuẩn hoá một lần bởi [SearchIndex].
     * Các nguồn con không xử lý chuẩn hoá lặp lại chuỗi truy vấn.
     */
    fun search(normalizedQuery: String): List<SearchResult>
}

data class GroupedSearchResults(
    val normalizedQuery: String,
    val routes: List<SearchResult.RouteResult> = emptyList(),
    val stops: List<SearchResult.StopResult> = emptyList(),
    val favorites: List<SearchResult.FavoriteResult> = emptyList()
) {
    val isEmpty: Boolean
        get() = routes.isEmpty() && stops.isEmpty() && favorites.isEmpty()

    val allResults: List<SearchResult>
        get() = routes + stops + favorites
}

class SearchIndex(
    private val sources: List<SearchSource>
) {
    fun search(rawQuery: String): GroupedSearchResults {
        val normalized = normalizeQuery(rawQuery)
        if (normalized.length < MIN_QUERY_LENGTH) {
            return GroupedSearchResults(normalizedQuery = normalized)
        }
        val routes = mutableListOf<SearchResult.RouteResult>()
        val stops = mutableListOf<SearchResult.StopResult>()
        val favorites = mutableListOf<SearchResult.FavoriteResult>()

        sources.forEach { source ->
            source.search(normalized).forEach { result ->
                when (result) {
                    is SearchResult.RouteResult -> routes += result
                    is SearchResult.StopResult -> stops += result
                    is SearchResult.FavoriteResult -> favorites += result
                }
            }
        }
        return GroupedSearchResults(
            normalizedQuery = normalized,
            routes = routes,
            stops = stops,
            favorites = favorites
        )
    }

    companion object {
        const val MIN_QUERY_LENGTH = 2

        fun from(
            data: BaselineData? = null,
            favorites: List<FavoritePlace> = emptyList()
        ): SearchIndex = SearchIndex(
            sources = buildList {
                if (data != null) {
                    add(RouteSearchSource(data))
                    add(StopSearchSource(data.stops))
                }
                if (favorites.isNotEmpty()) {
                    add(FavoriteSearchSource(favorites))
                }
            }
        )
    }
}

class RouteSearchSource(data: BaselineData) : SearchSource {
    private data class Entry(
        val result: SearchResult.RouteResult,
        val normalizedCode: String,
        val normalizedName: String,
        val normalizedEndpoints: String
    )

    private val entries: List<Entry> = run {
        val stops = data.stops.associateBy { it.id }
        val directions = data.directions.associateBy { it.id }
        data.routes.map { route: Route ->
            val visits = directions[route.directionIds.firstOrNull()]?.visits.orEmpty()
            val endpoints = listOfNotNull(
                stops[visits.firstOrNull()?.stopId]?.name,
                stops[visits.lastOrNull()?.stopId]?.name
            ).joinToString(" → ")
            val result = SearchResult.RouteResult(
                routeId = route.id,
                routeNo = route.routeNo,
                name = route.name,
                endpoints = endpoints
            )
            Entry(
                result = result,
                normalizedCode = normalizeQuery(route.routeNo),
                normalizedName = normalizeQuery(route.name),
                normalizedEndpoints = normalizeQuery(endpoints)
            )
        }.sortedWith { a, b -> naturalCompare(a.result.routeNo, b.result.routeNo) }
    }

    override fun search(normalizedQuery: String): List<SearchResult> {
        if (normalizedQuery.isEmpty()) return emptyList()
        val strippedQuery = normalizedQuery.trimStart('0').ifEmpty { normalizedQuery }
        return entries
            .mapNotNull { entry ->
                val strippedCode = entry.normalizedCode.trimStart('0').ifEmpty { entry.normalizedCode }
                val rank = when {
                    entry.normalizedCode == normalizedQuery || strippedCode == strippedQuery -> 0
                    entry.normalizedCode.startsWith(normalizedQuery) -> 1
                    entry.normalizedName == normalizedQuery -> 2
                    entry.normalizedName.startsWith(normalizedQuery) -> 3
                    matchesWordPrefix(entry.normalizedName, normalizedQuery) -> 4
                    matchesWordPrefix(entry.normalizedEndpoints, normalizedQuery) -> 5
                    else -> return@mapNotNull null
                }
                rank to entry
            }
            .sortedWith { a, b ->
                val rankCmp = a.first.compareTo(b.first)
                if (rankCmp != 0) rankCmp
                else naturalCompare(a.second.result.routeNo, b.second.result.routeNo)
            }
            .map { it.second.result }
    }
}

class StopSearchSource(stops: List<Stop>) : SearchSource {
    private data class Entry(
        val result: SearchResult.StopResult,
        val normalizedName: String,
        val normalizedKey: String
    )

    private val entries: List<Entry> = stops.map { stop ->
        val key = stop.searchKey.ifBlank { normalizeQuery("${stop.name} ${stop.address}") }
        Entry(
            result = SearchResult.StopResult(
                stationId = stop.id,
                name = stop.name,
                address = stop.address
            ),
            normalizedName = normalizeQuery(stop.name),
            normalizedKey = key
        )
    }.sortedWith { a, b ->
        val nameCmp = naturalCompare(a.result.name, b.result.name)
        if (nameCmp != 0) nameCmp else a.result.stationId.compareTo(b.result.stationId)
    }

    override fun search(normalizedQuery: String): List<SearchResult> {
        if (normalizedQuery.isEmpty()) return emptyList()
        return entries
            .mapNotNull { entry ->
                val rank = when {
                    entry.normalizedName == normalizedQuery -> 0
                    entry.normalizedName.startsWith(normalizedQuery) -> 1
                    matchesWordPrefix(entry.normalizedName, normalizedQuery) -> 2
                    matchesWordPrefix(entry.normalizedKey, normalizedQuery) -> 3
                    else -> return@mapNotNull null
                }
                rank to entry
            }
            .sortedWith { a, b ->
                val rankCmp = a.first.compareTo(b.first)
                if (rankCmp != 0) {
                    rankCmp
                } else {
                    val lenCmp = a.second.normalizedName.length.compareTo(b.second.normalizedName.length)
                    if (lenCmp != 0) {
                        lenCmp
                    } else {
                        val nameCmp = naturalCompare(a.second.result.name, b.second.result.name)
                        if (nameCmp != 0) nameCmp else a.second.result.stationId.compareTo(b.second.result.stationId)
                    }
                }
            }
            .map { it.second.result }
    }
}

class FavoriteSearchSource(favorites: List<FavoritePlace>) : SearchSource {
    private data class Entry(
        val result: SearchResult.FavoriteResult,
        val normalizedName: String,
        val normalizedLabel: String,
        val normalizedGroup: String
    )

    private val entries: List<Entry> = favorites.map { place ->
        Entry(
            result = SearchResult.FavoriteResult(
                placeId = place.id,
                name = place.name,
                label = place.label,
                group = place.group,
                lat = place.lat,
                lng = place.lng
            ),
            normalizedName = normalizeQuery(place.name),
            normalizedLabel = place.label?.let(::normalizeQuery).orEmpty(),
            normalizedGroup = place.group?.let(::normalizeQuery).orEmpty()
        )
    }.sortedWith { a, b ->
        val nameCmp = naturalCompare(a.result.name, b.result.name)
        if (nameCmp != 0) nameCmp else a.result.placeId.compareTo(b.result.placeId)
    }

    override fun search(normalizedQuery: String): List<SearchResult> {
        if (normalizedQuery.isEmpty()) return emptyList()
        return entries
            .filter { entry ->
                matchesWordPrefix(entry.normalizedName, normalizedQuery) ||
                    (entry.normalizedLabel.isNotEmpty() && matchesWordPrefix(entry.normalizedLabel, normalizedQuery)) ||
                    (entry.normalizedGroup.isNotEmpty() && matchesWordPrefix(entry.normalizedGroup, normalizedQuery))
            }
            .map { it.result }
    }
}
