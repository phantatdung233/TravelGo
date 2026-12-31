package com.travelgo.app.core.domain

import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.Headway
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.Route
import com.travelgo.app.core.model.RouteDirection
import com.travelgo.app.core.model.Stop
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin

private const val MIN_FLEET_SIZE = 2
private const val MAX_FLEET_SIZE = 6
private const val DEFAULT_HEADWAY_MINUTES = 15.0
private const val FALLBACK_SPEED_METERS_PER_MIN = 300.0
private const val MIN_FALLBACK_TRIP_MINUTES = 10.0
private const val MAX_FALLBACK_TRIP_MINUTES = 180.0
private const val DEFAULT_DWELL_MILLIS = 14_000L
private val SIGNED_INT_TOKEN = Regex("(?<!\\d)-?\\d+")

data class SimulatedBusPosition(
    val id: String,
    val routeId: Int,
    val directionIndex: Int,
    val busIndex: Int,
    val position: LatLng,
    val bearingDegrees: Float,
    val isDwelling: Boolean,
    val dwellingStopId: Int? = null
)

data class SimulatedStopEta(
    val routeId: Int,
    val stopId: Int,
    val directionIndex: Int,
    val secondsUntilArrival: Int,
    val isDwellingAtStop: Boolean
)

class SimulatedBusTracker private constructor(
    private val routesById: Map<Int, Route>,
    private val stopsById: Map<Int, Stop>,
    private val directionsByRouteId: Map<Int, List<RouteDirection>>,
    private val routeIdsByStopId: Map<Int, List<Int>>
) {
    private sealed interface TrackCacheEntry {
        data object Invalid : TrackCacheEntry
        data class Valid(val track: CompiledDirectionTrack) : TrackCacheEntry
    }

    private class CompiledLeg(
        val points: List<LatLng>,
        val cumulativeMeters: DoubleArray,
        val lengthMeters: Double,
        val initialBearing: Float?,
        val finalBearing: Float?
    )

    private class CompiledDirectionTrack(
        val routeId: Int,
        val directionIndex: Int,
        val fleetSize: Int,
        val cycleMillis: Long,
        val phaseOffsetMillis: Long,
        val dwellMillis: Long,
        val visitStopIds: IntArray,
        val visitIndicesByStopId: Map<Int, IntArray>,
        val visitArrivalMillis: LongArray,
        val visitDwellPositions: List<LatLng>,
        val visitDwellBearings: FloatArray,
        val legs: List<CompiledLeg>
    )

    private val compiledTracks = ConcurrentHashMap<String, TrackCacheEntry>()

    fun busesForRoute(
        routeId: Int,
        directionIndex: Int? = null,
        nowMillis: Long
    ): List<SimulatedBusPosition> {
        val directions = directionsByRouteId[routeId] ?: return emptyList()
        val selected = if (directionIndex == null) {
            directions
        } else {
            directions.filter { it.direction == directionIndex }
        }
        if (selected.isEmpty()) return emptyList()

        val result = ArrayList<SimulatedBusPosition>()
        for (direction in selected) {
            val track = trackFor(direction) ?: continue
            for (busIndex in 0 until track.fleetSize) {
                result.add(evaluateBus(track, busIndex, nowMillis))
            }
        }
        return result
    }

    fun nextEtaForStop(
        stopId: Int,
        routeId: Int,
        nowMillis: Long
    ): SimulatedStopEta? {
        val directions = directionsByRouteId[routeId] ?: return null
        var best: SimulatedStopEta? = null

        for (direction in directions) {
            if (direction.visits.none { it.stopId == stopId }) continue
            val track = trackFor(direction) ?: continue
            val visitIndices = track.visitIndicesByStopId[stopId] ?: continue

            for (visitIndex in visitIndices) {
                val arrival = track.visitArrivalMillis[visitIndex]
                val departure = arrival + track.dwellMillis
                for (busIndex in 0 until track.fleetSize) {
                    val busCyclePos = busCyclePositionMillis(track, busIndex, nowMillis)
                    val isDwelling = busCyclePos in arrival until departure
                    val waitMillis = when {
                        isDwelling -> 0L
                        busCyclePos < arrival -> arrival - busCyclePos
                        else -> (track.cycleMillis - busCyclePos) + arrival
                    }
                    val secondsUntilArrival = if (waitMillis == 0L) {
                        0
                    } else {
                        ((waitMillis + 999L) / 1_000L).toInt()
                    }
                    val candidate = SimulatedStopEta(
                        routeId = routeId,
                        stopId = stopId,
                        directionIndex = track.directionIndex,
                        secondsUntilArrival = secondsUntilArrival,
                        isDwellingAtStop = isDwelling
                    )
                    if (isBetterEta(candidate, best)) {
                        best = candidate
                    }
                }
            }
        }

        return best
    }

    fun nextEtasForStop(
        stopId: Int,
        nowMillis: Long
    ): Map<Int, SimulatedStopEta> {
        val routeIds = routeIdsByStopId[stopId] ?: return emptyMap()
        if (routeIds.isEmpty()) return emptyMap()
        val result = LinkedHashMap<Int, SimulatedStopEta>(routeIds.size)
        for (routeId in routeIds) {
            val eta = nextEtaForStop(stopId = stopId, routeId = routeId, nowMillis = nowMillis)
            if (eta != null) {
                result[routeId] = eta
            }
        }
        return result
    }

    private fun isBetterEta(candidate: SimulatedStopEta, current: SimulatedStopEta?): Boolean {
        if (current == null) return true
        if (candidate.secondsUntilArrival != current.secondsUntilArrival) {
            return candidate.secondsUntilArrival < current.secondsUntilArrival
        }
        if (candidate.isDwellingAtStop != current.isDwellingAtStop) {
            return candidate.isDwellingAtStop
        }
        return candidate.directionIndex < current.directionIndex
    }

    private fun trackFor(direction: RouteDirection): CompiledDirectionTrack? {
        val entry = compiledTracks.computeIfAbsent(direction.id) {
            val route = routesById[direction.routeId] ?: return@computeIfAbsent TrackCacheEntry.Invalid
            val compiled = compileDirectionTrack(route, direction, stopsById)
            if (compiled == null) TrackCacheEntry.Invalid else TrackCacheEntry.Valid(compiled)
        }
        return (entry as? TrackCacheEntry.Valid)?.track
    }

    private fun evaluateBus(
        track: CompiledDirectionTrack,
        busIndex: Int,
        nowMillis: Long
    ): SimulatedBusPosition {
        val cyclePos = busCyclePositionMillis(track, busIndex, nowMillis)
        val visitIndex = findVisitIndex(track.visitArrivalMillis, cyclePos)
        val visitArrival = track.visitArrivalMillis[visitIndex]
        val visitDeparture = visitArrival + track.dwellMillis
        val busId = "sim-bus-${track.routeId}-${track.directionIndex}-$busIndex"

        if (cyclePos < visitDeparture || visitIndex >= track.legs.size) {
            return SimulatedBusPosition(
                id = busId,
                routeId = track.routeId,
                directionIndex = track.directionIndex,
                busIndex = busIndex,
                position = track.visitDwellPositions[visitIndex],
                bearingDegrees = track.visitDwellBearings[visitIndex],
                isDwelling = true,
                dwellingStopId = track.visitStopIds[visitIndex]
            )
        }

        val leg = track.legs[visitIndex]
        val nextArrival = track.visitArrivalMillis[visitIndex + 1]
        val travelDuration = (nextArrival - visitDeparture).coerceAtLeast(1L)
        val fraction = ((cyclePos - visitDeparture).toDouble() / travelDuration.toDouble()).coerceIn(0.0, 1.0)
        val (point, bearing) = interpolatePointAndBearing(
            leg = leg,
            fraction = fraction,
            fallbackBearing = track.visitDwellBearings[visitIndex]
        )

        return SimulatedBusPosition(
            id = busId,
            routeId = track.routeId,
            directionIndex = track.directionIndex,
            busIndex = busIndex,
            position = point,
            bearingDegrees = bearing,
            isDwelling = false,
            dwellingStopId = null
        )
    }

    private fun busCyclePositionMillis(
        track: CompiledDirectionTrack,
        busIndex: Int,
        nowMillis: Long
    ): Long {
        val base = Math.floorMod(nowMillis, track.cycleMillis)
        val spacing = (busIndex.toLong() * track.cycleMillis) / track.fleetSize.toLong()
        return Math.floorMod(base + track.phaseOffsetMillis + spacing, track.cycleMillis)
    }

    private fun findVisitIndex(arrivals: LongArray, cyclePos: Long): Int {
        var low = 0
        var high = arrivals.lastIndex
        while (low < high) {
            val mid = (low + high + 1) ushr 1
            if (arrivals[mid] <= cyclePos) {
                low = mid
            } else {
                high = mid - 1
            }
        }
        return low
    }

    private fun interpolatePointAndBearing(
        leg: CompiledLeg,
        fraction: Double,
        fallbackBearing: Float
    ): Pair<LatLng, Float> {
        if (leg.lengthMeters <= 0.0 || leg.points.size < 2) {
            return leg.points.first() to (leg.initialBearing ?: fallbackBearing)
        }
        val targetDist = leg.lengthMeters * fraction
        var low = 0
        var high = leg.cumulativeMeters.lastIndex - 1
        while (low < high) {
            val mid = (low + high + 1) ushr 1
            if (leg.cumulativeMeters[mid] <= targetDist) {
                low = mid
            } else {
                high = mid - 1
            }
        }
        val segStart = leg.cumulativeMeters[low]
        val segEnd = leg.cumulativeMeters[low + 1]
        val segLen = segEnd - segStart
        val a = leg.points[low]
        val b = leg.points[low + 1]
        if (segLen <= 0.0) {
            return a to (leg.finalBearing ?: leg.initialBearing ?: fallbackBearing)
        }
        val localFraction = ((targetDist - segStart) / segLen).coerceIn(0.0, 1.0)
        val interpolated = LatLng(
            latitude = a.latitude + (b.latitude - a.latitude) * localFraction,
            longitude = a.longitude + (b.longitude - a.longitude) * localFraction
        )
        return interpolated to computeBearingDegrees(a, b)
    }

    companion object {
        fun from(data: BaselineData): SimulatedBusTracker {
            val routesById = data.routes.associateBy { it.id }
            val stopsById = data.stops.associateBy { it.id }
            val directionsByRouteId = data.directions
                .groupBy { it.routeId }
                .mapValues { (_, dirs) -> dirs.sortedBy { it.direction } }
            val routeIdsByStopId = buildStopToRouteIds(directionsByRouteId)
            return SimulatedBusTracker(
                routesById = routesById,
                stopsById = stopsById,
                directionsByRouteId = directionsByRouteId,
                routeIdsByStopId = routeIdsByStopId
            )
        }

        fun forRoute(
            route: Route,
            directions: List<RouteDirection>,
            stopsById: Map<Int, Stop>
        ): SimulatedBusTracker {
            val matchingDirs = directions
                .filter { it.routeId == route.id }
                .sortedBy { it.direction }
            val directionsByRouteId = if (matchingDirs.isEmpty()) {
                emptyMap()
            } else {
                mapOf(route.id to matchingDirs)
            }
            val routeIdsByStopId = buildStopToRouteIds(directionsByRouteId)
            return SimulatedBusTracker(
                routesById = mapOf(route.id to route),
                stopsById = stopsById,
                directionsByRouteId = directionsByRouteId,
                routeIdsByStopId = routeIdsByStopId
            )
        }

        private fun buildStopToRouteIds(
            directionsByRouteId: Map<Int, List<RouteDirection>>
        ): Map<Int, List<Int>> {
            val byStop = HashMap<Int, LinkedHashSet<Int>>()
            for ((routeId, dirs) in directionsByRouteId) {
                for (direction in dirs) {
                    for (visit in direction.visits) {
                        byStop.getOrPut(visit.stopId) { LinkedHashSet() }.add(routeId)
                    }
                }
            }
            return byStop.mapValues { (_, routeIds) -> routeIds.toList() }
        }

        private fun compileDirectionTrack(
            route: Route,
            direction: RouteDirection,
            stopsById: Map<Int, Stop>
        ): CompiledDirectionTrack? {
            val visits = direction.visits
            if (visits.size < 2) return null

            val legs = ArrayList<CompiledLeg>(visits.size - 1)
            var totalPathMeters = 0.0
            for (i in 1 until visits.size) {
                val rawPath = visits[i].segment.path
                val rawPoints = if (rawPath.size >= 2) {
                    rawPath
                } else {
                    val fromStop = stopsById[visits[i - 1].stopId]?.location ?: return null
                    val toStop = stopsById[visits[i].stopId]?.location ?: return null
                    listOf(fromStop, toStop)
                }
                val cleanedPoints = deduplicateConsecutivePoints(rawPoints)
                val cumulative = DoubleArray(cleanedPoints.size)
                for (p in 1 until cleanedPoints.size) {
                    cumulative[p] = cumulative[p - 1] + haversineMeters(cleanedPoints[p - 1], cleanedPoints[p])
                }
                val length = cumulative.last()
                val initialBearing = if (cleanedPoints.size >= 2 && length > 0.0) {
                    computeBearingDegrees(cleanedPoints[0], cleanedPoints[1])
                } else {
                    null
                }
                val finalBearing = if (cleanedPoints.size >= 2 && length > 0.0) {
                    computeBearingDegrees(cleanedPoints[cleanedPoints.lastIndex - 1], cleanedPoints.last())
                } else {
                    null
                }
                totalPathMeters += length
                legs.add(
                    CompiledLeg(
                        points = cleanedPoints,
                        cumulativeMeters = cumulative,
                        lengthMeters = length,
                        initialBearing = initialBearing,
                        finalBearing = finalBearing
                    )
                )
            }

            val tripMinutes = parseTripMinutes(route.timeOfTrip, totalPathMeters)
            val cycleMillis = (tripMinutes * 60_000.0).roundToLong().coerceAtLeast(1_000L)
            val headwayMinutes = averageHeadwayMinutes(route.headway)
            val fleetSize = (tripMinutes / headwayMinutes).roundToInt().coerceIn(MIN_FLEET_SIZE, MAX_FLEET_SIZE)

            val visitCount = visits.size
            val maxTotalDwell = (cycleMillis * 3L) / 4L
            val dwellMillis = if (visitCount.toLong() * DEFAULT_DWELL_MILLIS <= maxTotalDwell) {
                DEFAULT_DWELL_MILLIS
            } else {
                (maxTotalDwell / visitCount.toLong()).coerceAtLeast(1L)
            }
            val totalTravelMillis = (cycleMillis - visitCount.toLong() * dwellMillis).coerceAtLeast(1L)

            val visitStopIds = IntArray(visitCount) { visits[it].stopId }
            val visitIndicesByStopId = buildMap<Int, MutableList<Int>> {
                for (idx in 0 until visitCount) {
                    getOrPut(visitStopIds[idx]) { mutableListOf() }.add(idx)
                }
            }.mapValues { (_, indices) -> indices.toIntArray() }
            val visitArrivalMillis = LongArray(visitCount)
            val visitDwellPositions = ArrayList<LatLng>(visitCount)
            val visitDwellBearings = FloatArray(visitCount)

            val defaultTrackBearing = legs.firstNotNullOfOrNull { it.initialBearing } ?: 0f
            val totalWeight = if (totalPathMeters > 0.0) totalPathMeters else legs.size.toDouble()
            var cumulativeWeight = 0.0
            for (v in 0 until visitCount) {
                if (v == 0) {
                    visitArrivalMillis[0] = 0L
                    visitDwellPositions.add(legs[0].points.first())
                } else {
                    cumulativeWeight += if (totalPathMeters > 0.0) legs[v - 1].lengthMeters else 1.0
                    val cumTravelMillis = if (v == visitCount - 1) {
                        totalTravelMillis
                    } else {
                        ((cumulativeWeight / totalWeight) * totalTravelMillis)
                            .roundToLong()
                            .coerceIn(0L, totalTravelMillis)
                    }
                    visitArrivalMillis[v] = v.toLong() * dwellMillis + cumTravelMillis
                    visitDwellPositions.add(legs[v - 1].points.last())
                }

                // Preserve outgoing bearing while dwelling at origin/intermediate stops,
                // and preserve incoming bearing at the terminal stop.
                visitDwellBearings[v] = if (v < visitCount - 1) {
                    legs[v].initialBearing
                        ?: (if (v > 0) legs[v - 1].finalBearing else null)
                        ?: defaultTrackBearing
                } else {
                    legs[v - 1].finalBearing ?: defaultTrackBearing
                }
            }

            val phaseOffsetMillis = deterministicPhaseOffsetMillis(route.id, direction.direction, cycleMillis)
            return CompiledDirectionTrack(
                routeId = route.id,
                directionIndex = direction.direction,
                fleetSize = fleetSize,
                cycleMillis = cycleMillis,
                phaseOffsetMillis = phaseOffsetMillis,
                dwellMillis = dwellMillis,
                visitStopIds = visitStopIds,
                visitIndicesByStopId = visitIndicesByStopId,
                visitArrivalMillis = visitArrivalMillis,
                visitDwellPositions = visitDwellPositions,
                visitDwellBearings = visitDwellBearings,
                legs = legs
            )
        }

        private fun deduplicateConsecutivePoints(rawPoints: List<LatLng>): List<LatLng> {
            val out = ArrayList<LatLng>(rawPoints.size)
            for (point in rawPoints) {
                if (out.isEmpty() || haversineMeters(out.last(), point) > 1e-6) {
                    out.add(point)
                }
            }
            if (out.size == 1) {
                out.add(out[0])
            }
            return out
        }

        private fun computeBearingDegrees(from: LatLng, to: LatLng): Float {
            val lat1 = Math.toRadians(from.latitude)
            val lat2 = Math.toRadians(to.latitude)
            val dLon = Math.toRadians(to.longitude - from.longitude)
            val y = sin(dLon) * cos(lat2)
            val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
            if (x == 0.0 && y == 0.0) return 0f
            val degrees = ((Math.toDegrees(atan2(y, x)) % 360.0) + 360.0) % 360.0
            val asFloat = degrees.toFloat()
            return if (asFloat.isNaN() || asFloat >= 360f) 0f else asFloat
        }

        private fun parseTripMinutes(raw: String, totalPathMeters: Double): Double {
            val tokens = SIGNED_INT_TOKEN.findAll(raw)
                .mapNotNull { it.value.toIntOrNull()?.takeIf { n -> n > 0 } }
                .toList()
            if (tokens.isNotEmpty()) {
                return tokens.average()
            }
            val estimated = totalPathMeters / FALLBACK_SPEED_METERS_PER_MIN
            return estimated.coerceIn(MIN_FALLBACK_TRIP_MINUTES, MAX_FALLBACK_TRIP_MINUTES)
        }

        private fun averageHeadwayMinutes(headway: Headway): Double = when {
            headway.minimum > 0 && headway.maximum >= headway.minimum ->
                (headway.minimum + headway.maximum) / 2.0
            headway.minimum > 0 -> headway.minimum.toDouble()
            headway.maximum > 0 -> headway.maximum.toDouble()
            else -> DEFAULT_HEADWAY_MINUTES
        }

        private fun deterministicPhaseOffsetMillis(
            routeId: Int,
            directionIndex: Int,
            cycleMillis: Long
        ): Long {
            if (cycleMillis <= 1L) return 0L
            var h = ((routeId.toLong() * -7046029254386353131L) xor
                (directionIndex.toLong() * -4658895280553007687L)) xor 5871781006564002453L
            h = (h xor (h ushr 30)) * -4658895280553007687L
            h = (h xor (h ushr 27)) * -7723592293110705685L
            h = h xor (h ushr 31)
            return Math.floorMod(h, cycleMillis)
        }
    }
}
