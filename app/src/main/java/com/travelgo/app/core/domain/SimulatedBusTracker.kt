package com.travelgo.app.core.domain

import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.Route
import com.travelgo.app.core.model.RouteDirection
import com.travelgo.app.core.model.SIMULATED_ARRIVING_SOON_THRESHOLD_SECONDS
import com.travelgo.app.core.model.Stop
import com.travelgo.app.core.model.averageMinutes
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
private const val MAX_PARSED_TRIP_MINUTES = 360.0
private const val DEFAULT_DWELL_MILLIS = 14_000L
private val SIGNED_INT_TOKEN = Regex("(?<!\\d)-?\\d+")

// SplitMix64 golden-ratio & finalizer mixing constants for deterministic per-(route, direction) phase offsets.
private const val SPLITMIX64_GAMMA = -7046029254386353131L // 0x9E3779B97F4A7C15
private const val SPLITMIX64_MIX1 = -4658895280553007687L // 0xBF58476D1CE4E5B9
private const val SPLITMIX64_MIX2 = -7723592293110705685L // 0x94D049BB133111EB
private const val SPLITMIX64_SEED = 5871781006564002453L // 0x517CC1B727220A95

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
) {
    val isArrivingSoon: Boolean
        get() = secondsUntilArrival < SIMULATED_ARRIVING_SOON_THRESHOLD_SECONDS
}

class SimulatedBusTracker private constructor(
    private val routesById: Map<Int, Route>,
    private val stopsById: Map<Int, Stop>,
    private val directionsByRouteId: Map<Int, List<RouteDirection>>,
    private val directionsByStopThenRoute: Map<Int, Map<Int, List<RouteDirection>>>
) {
    private sealed interface ScheduleCacheEntry {
        data object Invalid : ScheduleCacheEntry
        data class Valid(val schedule: CompiledDirectionSchedule) : ScheduleCacheEntry
    }

    private sealed interface GeometryCacheEntry {
        data object Invalid : GeometryCacheEntry
        data class Valid(val geometry: CompiledDirectionGeometry) : GeometryCacheEntry
    }

    private class CompiledLeg(
        val points: List<LatLng>,
        val cumulativeMeters: DoubleArray,
        val lengthMeters: Double,
        val initialBearing: Float?,
        val finalBearing: Float?
    )

    private class CompiledDirectionSchedule(
        val routeId: Int,
        val directionIndex: Int,
        val fleetSize: Int,
        val cycleMillis: Long,
        val phaseOffsetMillis: Long,
        val dwellMillis: Long,
        val visitStopIds: IntArray,
        val visitIndicesByStopId: Map<Int, IntArray>,
        val visitArrivalMillis: LongArray
    )

    private class CompiledDirectionGeometry(
        val legs: List<CompiledLeg>,
        val visitDwellPositions: List<LatLng>,
        val visitDwellBearings: FloatArray
    )

    private val compiledSchedules = ConcurrentHashMap<String, ScheduleCacheEntry>()
    private val compiledGeometries = ConcurrentHashMap<String, GeometryCacheEntry>()

    internal fun compiledScheduleCountForTest(): Int = compiledSchedules.size

    internal fun compiledGeometryCountForTest(): Int = compiledGeometries.size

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
            val schedule = scheduleFor(direction) ?: continue
            val geometry = geometryFor(direction) ?: continue
            for (busIndex in 0 until schedule.fleetSize) {
                result.add(evaluateBus(schedule, geometry, busIndex, nowMillis))
            }
        }
        return result
    }

    fun nextEtaForStop(
        stopId: Int,
        routeId: Int,
        nowMillis: Long
    ): SimulatedStopEta? {
        val directions = directionsByStopThenRoute[stopId]?.get(routeId) ?: return null
        return computeBestEta(stopId, routeId, directions, nowMillis)
    }

    fun nextEtasForStop(
        stopId: Int,
        nowMillis: Long
    ): Map<Int, SimulatedStopEta> {
        val routesAtStop = directionsByStopThenRoute[stopId] ?: return emptyMap()
        if (routesAtStop.isEmpty()) return emptyMap()
        val result = LinkedHashMap<Int, SimulatedStopEta>(routesAtStop.size)
        for ((routeId, directions) in routesAtStop) {
            val eta = computeBestEta(stopId, routeId, directions, nowMillis)
            if (eta != null) {
                result[routeId] = eta
            }
        }
        return result
    }

    private fun computeBestEta(
        stopId: Int,
        routeId: Int,
        directions: List<RouteDirection>,
        nowMillis: Long
    ): SimulatedStopEta? {
        var best: SimulatedStopEta? = null
        for (direction in directions) {
            val schedule = scheduleFor(direction) ?: continue
            val visitIndices = schedule.visitIndicesByStopId[stopId] ?: continue

            for (visitIndex in visitIndices) {
                val arrival = schedule.visitArrivalMillis[visitIndex]
                val departure = arrival + schedule.dwellMillis
                for (busIndex in 0 until schedule.fleetSize) {
                    val busCyclePos = busCyclePositionMillis(schedule, busIndex, nowMillis)
                    val isDwelling = busCyclePos in arrival until departure
                    val waitMillis = when {
                        isDwelling -> 0L
                        busCyclePos < arrival -> arrival - busCyclePos
                        else -> (schedule.cycleMillis - busCyclePos) + arrival
                    }
                    val secondsUntilArrival = if (waitMillis == 0L) {
                        0
                    } else {
                        ((waitMillis + 999L) / 1_000L).toInt()
                    }
                    val candidate = SimulatedStopEta(
                        routeId = routeId,
                        stopId = stopId,
                        directionIndex = schedule.directionIndex,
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

    private fun scheduleFor(direction: RouteDirection): CompiledDirectionSchedule? {
        val entry = compiledSchedules.computeIfAbsent(direction.id) {
            val route = routesById[direction.routeId] ?: return@computeIfAbsent ScheduleCacheEntry.Invalid
            val compiled = compileDirectionSchedule(route, direction, stopsById)
            if (compiled == null) ScheduleCacheEntry.Invalid else ScheduleCacheEntry.Valid(compiled)
        }
        return (entry as? ScheduleCacheEntry.Valid)?.schedule
    }

    private fun geometryFor(direction: RouteDirection): CompiledDirectionGeometry? {
        val entry = compiledGeometries.computeIfAbsent(direction.id) {
            val compiled = compileDirectionGeometry(direction, stopsById)
            if (compiled == null) GeometryCacheEntry.Invalid else GeometryCacheEntry.Valid(compiled)
        }
        return (entry as? GeometryCacheEntry.Valid)?.geometry
    }

    private fun evaluateBus(
        schedule: CompiledDirectionSchedule,
        geometry: CompiledDirectionGeometry,
        busIndex: Int,
        nowMillis: Long
    ): SimulatedBusPosition {
        val cyclePos = busCyclePositionMillis(schedule, busIndex, nowMillis)
        val visitIndex = findVisitIndex(schedule.visitArrivalMillis, cyclePos)
        val visitArrival = schedule.visitArrivalMillis[visitIndex]
        val visitDeparture = visitArrival + schedule.dwellMillis
        val busId = "sim-bus-${schedule.routeId}-${schedule.directionIndex}-$busIndex"

        if (cyclePos < visitDeparture || visitIndex >= geometry.legs.size) {
            return SimulatedBusPosition(
                id = busId,
                routeId = schedule.routeId,
                directionIndex = schedule.directionIndex,
                busIndex = busIndex,
                position = geometry.visitDwellPositions[visitIndex],
                bearingDegrees = geometry.visitDwellBearings[visitIndex],
                isDwelling = true,
                dwellingStopId = schedule.visitStopIds[visitIndex]
            )
        }

        val leg = geometry.legs[visitIndex]
        val nextArrival = schedule.visitArrivalMillis[visitIndex + 1]
        val travelDuration = (nextArrival - visitDeparture).coerceAtLeast(1L)
        val fraction = ((cyclePos - visitDeparture).toDouble() / travelDuration.toDouble()).coerceIn(0.0, 1.0)
        val (point, bearing) = interpolatePointAndBearing(
            leg = leg,
            fraction = fraction,
            fallbackBearing = geometry.visitDwellBearings[visitIndex]
        )

        return SimulatedBusPosition(
            id = busId,
            routeId = schedule.routeId,
            directionIndex = schedule.directionIndex,
            busIndex = busIndex,
            position = point,
            bearingDegrees = bearing,
            isDwelling = false,
            dwellingStopId = null
        )
    }

    private fun busCyclePositionMillis(
        schedule: CompiledDirectionSchedule,
        busIndex: Int,
        nowMillis: Long
    ): Long {
        val base = Math.floorMod(nowMillis, schedule.cycleMillis)
        val spacing = (busIndex.toLong() * schedule.cycleMillis) / schedule.fleetSize.toLong()
        return Math.floorMod(base + schedule.phaseOffsetMillis + spacing, schedule.cycleMillis)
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
            val directionsByStopThenRoute = buildStopRouteDirectionsIndex(directionsByRouteId)
            return SimulatedBusTracker(
                routesById = routesById,
                stopsById = stopsById,
                directionsByRouteId = directionsByRouteId,
                directionsByStopThenRoute = directionsByStopThenRoute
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
            val directionsByStopThenRoute = buildStopRouteDirectionsIndex(directionsByRouteId)
            return SimulatedBusTracker(
                routesById = mapOf(route.id to route),
                stopsById = stopsById,
                directionsByRouteId = directionsByRouteId,
                directionsByStopThenRoute = directionsByStopThenRoute
            )
        }

        private fun buildStopRouteDirectionsIndex(
            directionsByRouteId: Map<Int, List<RouteDirection>>
        ): Map<Int, Map<Int, List<RouteDirection>>> {
            val byStop = HashMap<Int, LinkedHashMap<Int, ArrayList<RouteDirection>>>()
            for ((routeId, dirs) in directionsByRouteId) {
                for (direction in dirs) {
                    for (visit in direction.visits) {
                        val routeDirs = byStop
                            .getOrPut(visit.stopId) { LinkedHashMap() }
                            .getOrPut(routeId) { ArrayList(2) }
                        if (routeDirs.lastOrNull() !== direction) {
                            routeDirs.add(direction)
                        }
                    }
                }
            }
            return byStop
        }

        private fun compileDirectionSchedule(
            route: Route,
            direction: RouteDirection,
            stopsById: Map<Int, Stop>
        ): CompiledDirectionSchedule? {
            val visits = direction.visits
            val visitCount = visits.size
            if (visitCount < 2) return null

            val legCount = visitCount - 1
            val legLengths = DoubleArray(legCount)
            var totalPathMeters = 0.0
            for (i in 1 until visitCount) {
                val segment = visits[i].segment
                if (segment.path.size < 2 &&
                    (stopsById[visits[i - 1].stopId] == null || stopsById[visits[i].stopId] == null)
                ) {
                    return null
                }
                val rawLength = segment.lengthMeters
                val legMeters = if (rawLength > 0.0 && rawLength.isFinite()) {
                    rawLength
                } else {
                    val fromLoc = stopsById[visits[i - 1].stopId]?.location
                        ?: segment.path.firstOrNull()
                        ?: return null
                    val toLoc = stopsById[visits[i].stopId]?.location
                        ?: segment.path.lastOrNull()
                        ?: return null
                    haversineMeters(fromLoc, toLoc)
                }
                legLengths[i - 1] = legMeters
                totalPathMeters += legMeters
            }

            val tripMinutes = parseTripMinutes(route.timeOfTrip, totalPathMeters)
            val cycleMillis = (tripMinutes * 60_000.0).roundToLong().coerceAtLeast(1_000L)
            val headwayMinutes = route.headway.averageMinutes(DEFAULT_HEADWAY_MINUTES)
            val fleetSize = (tripMinutes / headwayMinutes).roundToInt().coerceIn(MIN_FLEET_SIZE, MAX_FLEET_SIZE)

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
            val totalWeight = if (totalPathMeters > 0.0) totalPathMeters else legCount.toDouble()
            var cumulativeWeight = 0.0
            for (v in 1 until visitCount) {
                cumulativeWeight += if (totalPathMeters > 0.0) legLengths[v - 1] else 1.0
                val cumTravelMillis = if (v == visitCount - 1) {
                    totalTravelMillis
                } else {
                    ((cumulativeWeight / totalWeight) * totalTravelMillis)
                        .roundToLong()
                        .coerceIn(0L, totalTravelMillis)
                }
                visitArrivalMillis[v] = v.toLong() * dwellMillis + cumTravelMillis
            }

            val phaseOffsetMillis = deterministicPhaseOffsetMillis(route.id, direction.direction, cycleMillis)
            return CompiledDirectionSchedule(
                routeId = route.id,
                directionIndex = direction.direction,
                fleetSize = fleetSize,
                cycleMillis = cycleMillis,
                phaseOffsetMillis = phaseOffsetMillis,
                dwellMillis = dwellMillis,
                visitStopIds = visitStopIds,
                visitIndicesByStopId = visitIndicesByStopId,
                visitArrivalMillis = visitArrivalMillis
            )
        }

        private fun compileDirectionGeometry(
            direction: RouteDirection,
            stopsById: Map<Int, Stop>
        ): CompiledDirectionGeometry? {
            val visits = direction.visits
            val visitCount = visits.size
            if (visitCount < 2) return null

            val legs = ArrayList<CompiledLeg>(visitCount - 1)
            for (i in 1 until visitCount) {
                val rawPath = visits[i].segment.path
                val rawPoints = if (rawPath.size >= 2) {
                    rawPath
                } else {
                    val fromStop = stopsById[visits[i - 1].stopId]?.location ?: return null
                    val toStop = stopsById[visits[i].stopId]?.location ?: return null
                    listOf(fromStop, toStop)
                }
                legs.add(compileLegSinglePass(rawPoints))
            }

            val visitDwellPositions = ArrayList<LatLng>(visitCount)
            val visitDwellBearings = FloatArray(visitCount)
            val defaultTrackBearing = legs.firstNotNullOfOrNull { it.initialBearing } ?: 0f
            for (v in 0 until visitCount) {
                visitDwellPositions.add(
                    if (v == 0) legs[0].points.first() else legs[v - 1].points.last()
                )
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

            return CompiledDirectionGeometry(
                legs = legs,
                visitDwellPositions = visitDwellPositions,
                visitDwellBearings = visitDwellBearings
            )
        }

        private fun compileLegSinglePass(rawPoints: List<LatLng>): CompiledLeg {
            val cleanedPoints = ArrayList<LatLng>(rawPoints.size.coerceAtLeast(2))
            val cumulativeBuf = DoubleArray(rawPoints.size.coerceAtLeast(2))
            var totalMeters = 0.0
            for (point in rawPoints) {
                if (cleanedPoints.isEmpty()) {
                    cleanedPoints.add(point)
                    cumulativeBuf[0] = 0.0
                } else {
                    val stepMeters = haversineMeters(cleanedPoints.last(), point)
                    if (stepMeters > 1e-6) {
                        totalMeters += stepMeters
                        cumulativeBuf[cleanedPoints.size] = totalMeters
                        cleanedPoints.add(point)
                    }
                }
            }
            if (cleanedPoints.size == 1) {
                cleanedPoints.add(cleanedPoints[0])
                cumulativeBuf[1] = 0.0
            }
            val cumulative = if (cumulativeBuf.size == cleanedPoints.size) {
                cumulativeBuf
            } else {
                cumulativeBuf.copyOf(cleanedPoints.size)
            }
            val initialBearing = if (cleanedPoints.size >= 2 && totalMeters > 0.0) {
                computeBearingDegrees(cleanedPoints[0], cleanedPoints[1])
            } else {
                null
            }
            val finalBearing = if (cleanedPoints.size >= 2 && totalMeters > 0.0) {
                computeBearingDegrees(cleanedPoints[cleanedPoints.lastIndex - 1], cleanedPoints.last())
            } else {
                null
            }
            return CompiledLeg(
                points = cleanedPoints,
                cumulativeMeters = cumulative,
                lengthMeters = totalMeters,
                initialBearing = initialBearing,
                finalBearing = finalBearing
            )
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
                return tokens.average().coerceAtMost(MAX_PARSED_TRIP_MINUTES)
            }
            val estimated = totalPathMeters / FALLBACK_SPEED_METERS_PER_MIN
            return estimated.coerceIn(MIN_FALLBACK_TRIP_MINUTES, MAX_FALLBACK_TRIP_MINUTES)
        }

        private fun deterministicPhaseOffsetMillis(
            routeId: Int,
            directionIndex: Int,
            cycleMillis: Long
        ): Long {
            if (cycleMillis <= 1L) return 0L
            var h = ((routeId.toLong() * SPLITMIX64_GAMMA) xor
                (directionIndex.toLong() * SPLITMIX64_MIX1)) xor SPLITMIX64_SEED
            h = (h xor (h ushr 30)) * SPLITMIX64_MIX1
            h = (h xor (h ushr 27)) * SPLITMIX64_MIX2
            h = h xor (h ushr 31)
            return Math.floorMod(h, cycleMillis)
        }
    }
}
