package com.travelgo.app.core.domain

import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.Route
import com.travelgo.app.core.model.RouteDirection
import com.travelgo.app.core.model.Stop
import com.travelgo.app.core.model.matchesWordPrefix
import com.travelgo.app.core.model.naturalCompare
import com.travelgo.app.core.model.normalizeQuery
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

fun haversineMeters(a: LatLng, b: LatLng): Double {
    val lat = Math.toRadians(b.latitude - a.latitude)
    val lon = Math.toRadians(b.longitude - a.longitude)
    val h = sin(lat / 2).pow(2) + cos(Math.toRadians(a.latitude)) *
        cos(Math.toRadians(b.latitude)) * sin(lon / 2).pow(2)
    return 2 * 6371000.0 * asin(sqrt(h.coerceIn(0.0, 1.0)))
}

data class NearbyStop(val stop: Stop, val meters: Double)

fun nearbyStops(stops: Collection<Stop>, center: LatLng, radius: Int): List<NearbyStop> =
    stops.mapNotNull { stop ->
        val meters = haversineMeters(center, stop.location)
        if (meters <= radius + 1e-8) NearbyStop(stop, meters) else null
    }.distinctBy { it.stop.id }.sortedWith(compareBy({ it.meters }, { it.stop.id }))

data class StationRoute(val route: Route, val directions: List<String>)

class StationIndex(data: BaselineData) {
    val stops = data.stops.associateBy { it.id }
    private val routes = data.routes.associateBy { it.id }
    private val byStop = buildMap<Int, MutableList<RouteDirection>> {
        for (direction in data.directions) {
            for (visit in direction.visits.distinctBy { it.stopId }) {
                getOrPut(visit.stopId) { mutableListOf() }.add(direction)
            }
        }
    }
    private val keys = stops.mapValues { (_, stop) -> normalizeQuery(stop.name) to normalizeQuery(stop.address) }

    // null keeps the nearby list visible until the query reaches two characters.
    fun search(input: String): List<Stop>? {
        val query = normalizeQuery(input)
        if (query.length < 2) return null
        return stops.values
            .mapNotNull { stop ->
                val (name, address) = keys.getValue(stop.id)
                val rank = when {
                    name == query -> 0
                    name.startsWith(query) -> 1
                    matchesWordPrefix(name, query) -> 2
                    matchesWordPrefix(address, query) -> 3
                    else -> return@mapNotNull null
                }
                Triple(rank, name.length, stop)
            }
            .sortedWith { a, b ->
                val rankCmp = a.first.compareTo(b.first)
                if (rankCmp != 0) {
                    rankCmp
                } else {
                    val lenCmp = a.second.compareTo(b.second)
                    if (lenCmp != 0) {
                        lenCmp
                    } else {
                        val nameCmp = naturalCompare(a.third.name, b.third.name)
                        if (nameCmp != 0) nameCmp else a.third.id.compareTo(b.third.id)
                    }
                }
            }
            .map { it.third }
    }

    fun routeCount(id: Int) = byStop[id].orEmpty().distinctBy { it.routeId }.size

    fun services(id: Int): List<StationRoute> = byStop[id].orEmpty().groupBy { it.routeId }
        .map { (routeId, directions) ->
            StationRoute(routes.getValue(routeId), directions.map { direction ->
                val visits = direction.visits
                val positions = visits.indices.filter { visits[it].stopId == id }
                    .joinToString(", ") { "${it + 1}/${visits.size}" }
                "${direction.name} · $positions"
            })
        }.sortedWith { a, b -> naturalCompare(a.route.routeNo, b.route.routeNo) }
}
