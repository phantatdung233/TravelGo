package com.example.travelgo.domain

import com.example.travelgo.domain.model.BaselineData
import com.example.travelgo.domain.model.FareStatus
import com.example.travelgo.domain.model.Headway
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.domain.model.Route
import com.example.travelgo.domain.model.RouteDirection
import com.example.travelgo.domain.model.RouteGroup
import com.example.travelgo.domain.model.Stop
import java.util.PriorityQueue
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Tham số cấu hình cho [JourneyPlanner]. Đặt tên hằng rõ ràng để tầng UI
 * (ví dụ màn Giới thiệu) hiển thị lại đúng thông số thuật toán đang dùng.
 */
data class PlanningConfig(
    val speedKmh: Double = DEFAULT_SPEED_KMH,
    val missingShapeFactor: Double = DEFAULT_MISSING_SHAPE_FACTOR,
    val defaultWaitMinutes: Int = DEFAULT_WAIT_MINUTES,
    val topStops: Int = DEFAULT_TOP_STOPS,
    val maxTransferWalkMeters: Int = DEFAULT_MAX_TRANSFER_WALK_METERS,
    val maxEndWalkMeters: Int = DEFAULT_MAX_END_WALK_METERS,
    val candidateRadiusMeters: Int = DEFAULT_CANDIDATE_RADIUS_METERS,
    val transferPenaltyWalkDedupeMeters: Int = DEFAULT_WALK_DEDUPE_METERS,
    val maxPlans: Int = DEFAULT_MAX_PLANS,
    val maxTransfers: Int = DEFAULT_MAX_TRANSFERS
) {
    init {
        require(speedKmh.isFinite() && speedKmh > 0.0) { "speedKmh must be finite and positive" }
        require(missingShapeFactor.isFinite() && missingShapeFactor > 0.0) {
            "missingShapeFactor must be finite and positive"
        }
        require(defaultWaitMinutes >= 0) { "defaultWaitMinutes must be non-negative" }
        require(topStops > 0) { "topStops must be positive" }
        require(maxTransferWalkMeters >= 0) { "maxTransferWalkMeters must be non-negative" }
        require(maxEndWalkMeters >= 0) { "maxEndWalkMeters must be non-negative" }
        require(candidateRadiusMeters >= 0) { "candidateRadiusMeters must be non-negative" }
        require(transferPenaltyWalkDedupeMeters >= 0) {
            "transferPenaltyWalkDedupeMeters must be non-negative"
        }
        require(maxPlans > 0) { "maxPlans must be positive" }
        require(maxTransfers >= 0) { "maxTransfers must be non-negative" }
    }

    val speedMetersPerSecond: Double get() = speedKmh * 1000.0 / 3600.0

    companion object {
        const val DEFAULT_SPEED_KMH: Double = 18.0
        const val DEFAULT_MISSING_SHAPE_FACTOR: Double = 1.3
        const val DEFAULT_WAIT_MINUTES: Int = 3
        const val DEFAULT_TOP_STOPS: Int = 10
        const val DEFAULT_MAX_TRANSFER_WALK_METERS: Int = 200
        const val DEFAULT_MAX_END_WALK_METERS: Int = 800
        const val DEFAULT_CANDIDATE_RADIUS_METERS: Int = 2000
        const val DEFAULT_WALK_DEDUPE_METERS: Int = 50
        const val DEFAULT_MAX_PLANS: Int = 3
        const val DEFAULT_MAX_TRANSFERS: Int = 1
    }
}

enum class RankingMode {
    FEWEST_TRANSFERS,
    FASTEST,
    LEAST_WALKING
}

sealed interface Leg {
    data class Walk(
        val from: LatLng,
        val to: LatLng,
        val geometry: List<LatLng>,
        val meters: Double,
        val seconds: Int
    ) : Leg

    data class Ride(
        val routeId: Int,
        val directionId: String,
        val boardStationId: Int,
        val alightStationId: Int,
        val stopCount: Int,
        val geometry: List<LatLng>,
        val estimated: Boolean,
        val fare: FareStatus = FareStatus.FareMissing,
        val seconds: Int = 0,
        val waitSeconds: Int = 0,
        val distanceMeters: Double = 0.0
    ) : Leg
}

data class PlanFare(
    val totalAmountVnd: Int?,
    val hasConflict: Boolean,
    val hasMissing: Boolean,
    val legFares: List<FareStatus>
)

data class Plan(
    val legs: List<Leg>,
    val totalSeconds: Int,
    val transferCount: Int,
    val walkMeters: Double,
    val fare: PlanFare,
    val estimated: Boolean = false
) {
    val totalDistanceMeters: Double
        get() = legs.sumOf { leg ->
            when (leg) {
                is Leg.Walk -> leg.meters
                is Leg.Ride -> leg.distanceMeters
            }
        }
}

sealed interface PlanResult {
    data class Ready(val plans: List<Plan>) : PlanResult
    data object NoRoute : PlanResult
    data object OriginTooFar : PlanResult
    data object DestinationTooFar : PlanResult
    data object WalkUnavailable : PlanResult
}

/**
 * Đổi thứ tự xếp hạng trên danh sách [Plan] đã dựng mà không chạy lại Dijkstra hay gọi mạng.
 */
fun List<Plan>.rankedBy(mode: RankingMode): List<Plan> = when (mode) {
    RankingMode.FEWEST_TRANSFERS -> sortedWith(
        compareBy<Plan>({ it.transferCount }, { it.totalSeconds }, { it.walkMeters })
    )
    RankingMode.FASTEST -> sortedWith(
        compareBy<Plan>({ it.totalSeconds }, { it.transferCount }, { it.walkMeters })
    )
    RankingMode.LEAST_WALKING -> sortedWith(
        compareBy<Plan>({ it.walkMeters }, { it.totalSeconds }, { it.transferCount })
    )
}

internal fun summarizeFares(fares: List<FareStatus>): PlanFare {
    val hasConflict = fares.any { it is FareStatus.FareConflict }
    val hasMissing = fares.any { it is FareStatus.FareMissing }
    val total = if (hasConflict || hasMissing || fares.isEmpty()) {
        null
    } else {
        fares.sumOf { (it as FareStatus.Normal).amountVnd }
    }
    return PlanFare(
        totalAmountVnd = total,
        hasConflict = hasConflict,
        hasMissing = hasMissing,
        legFares = fares
    )
}

fun interface RoutePlanner {
    suspend fun plan(origin: PlacePoint, destination: PlacePoint): PlanResult
}

/**
 * Thuật toán tìm đường xe buýt A→B thuần Kotlin bằng Dijkstra có trạng thái (`ADR-0001`).
 * Chỉ xét các Tuyến phổ thông (`RouteGroup.REGULAR`), giới hạn tối đa [PlanningConfig.maxTransfers]
 * lần chuyển tuyến (mặc định `1`), và trả về tối đa [PlanningConfig.maxPlans] phương án đã khử trùng.
 */
class JourneyPlanner(
    data: BaselineData,
    private val walk: WalkRouteProvider,
    val config: PlanningConfig = PlanningConfig()
) : RoutePlanner {
    private val stopsById: Map<Int, Stop> = data.stops.associateBy { it.id }
    private val regularRoutes: Map<Int, Route> = data.routes
        .asSequence()
        .filter { it.group == RouteGroup.REGULAR }
        .associateBy { it.id }

    private val directions: List<GraphDirection>
    private val boardingsByStopId: Map<Int, List<VisitRef>>
    private val regularStops: List<Stop>

    init {
        val speedMs = config.speedMetersPerSecond
        val builtDirections = mutableListOf<GraphDirection>()
        val boardingMap = HashMap<Int, MutableList<VisitRef>>()
        val regularStopIds = HashSet<Int>()

        for (direction in data.directions) {
            val route = regularRoutes[direction.routeId] ?: continue
            if (direction.visits.size < 2) continue
            val dirIdx = builtDirections.size
            val graphDir = buildGraphDirection(direction, route, speedMs)
            builtDirections += graphDir

            for (visitIdx in graphDir.stopIds.indices) {
                val stopId = graphDir.stopIds[visitIdx]
                regularStopIds += stopId
                if (visitIdx < graphDir.stopIds.lastIndex) {
                    boardingMap.getOrPut(stopId) { mutableListOf() } += VisitRef(dirIdx, visitIdx)
                }
            }
        }

        directions = builtDirections
        boardingsByStopId = boardingMap
        regularStops = regularStopIds.mapNotNull { stopsById[it] }
    }

    override suspend fun plan(origin: PlacePoint, destination: PlacePoint): PlanResult {
        val originLatLng = LatLng(origin.lat, origin.lng)
        val destLatLng = LatLng(destination.lat, destination.lng)

        val originCandidates = nearbyStops(regularStops, originLatLng, config.candidateRadiusMeters)
            .take(config.topStops)
        if (originCandidates.isEmpty()) return PlanResult.OriginTooFar

        val destCandidates = nearbyStops(regularStops, destLatLng, config.candidateRadiusMeters)
            .take(config.topStops)
        if (destCandidates.isEmpty()) return PlanResult.DestinationTooFar

        if (isSameWalkPoint(originLatLng, destLatLng)) return PlanResult.NoRoute

        val walkSession = WalkSession(walk)
        val originWarm = walk.warm(originLatLng, originCandidates.map { it.stop.location })
        val destWarm = walk.warm(destLatLng, destCandidates.map { it.stop.location })

        val failedOriginCoords = originWarm.failed.mapTo(HashSet()) { it.to }
        val failedDestCoords = destWarm.failed.mapTo(HashSet()) { it.to }
        if (originWarm.failed.any { it.error.isServiceFailure() } ||
            destWarm.failed.any { it.error.isServiceFailure() }
        ) {
            walkSession.sawServiceError = true
        }

        val validOriginWalks = HashMap<Int, WalkInfo>()
        for (candidate in originCandidates) {
            val stop = candidate.stop
            if (stop.location in failedOriginCoords) continue
            val result = walkSession.get(originLatLng, stop.location)
            if (result != null && result.meters <= config.maxEndWalkMeters + EPSILON) {
                validOriginWalks[stop.id] = result
            }
        }

        val validDestWalks = HashMap<Int, WalkInfo>()
        for (candidate in destCandidates) {
            val stop = candidate.stop
            if (stop.location in failedDestCoords) continue
            // Gọi theo đúng chiều đã làm ấm cache `warm(destination, destCandidates)`.
            val result = walkSession.get(destLatLng, stop.location)
            if (result != null && result.meters <= config.maxEndWalkMeters + EPSILON) {
                validDestWalks[stop.id] = result.reversed(from = stop.location, to = destLatLng)
            }
        }

        if (validOriginWalks.isEmpty() || validDestWalks.isEmpty()) {
            return if (walkSession.sawServiceError) PlanResult.WalkUnavailable else PlanResult.NoRoute
        }

        // Tiền xử lý các nút có thể chạm tới ít nhất 1 trạm xuống hợp lệ trên chặng cuối,
        // giúp cắt bỏ các cặp chuyển tuyến vô ích mà vẫn bảo toàn tính tối ưu chính xác.
        val leg2BoardingsByStop = buildLeg2Boardings(validDestWalks.keys)
        val leg2StopIndex = SpatialGrid(
            stops = leg2BoardingsByStop.keys.mapNotNull { stopsById[it] },
            cellMeters = (config.maxTransferWalkMeters.coerceAtLeast(100)) * 1.25
        )

        val queue = PriorityQueue<QueueNode>(
            compareBy<QueueNode>({ it.totalSeconds }, { it.transfersUsed }, { it.walkMeters })
        )
        val bestCost = HashMap<Long, Double>()
        val candidates = mutableListOf<CandidatePlan>()

        // 1. Cạnh điểm đi → trạm lên đầu tiên + lên tuyến (+ thời gian chờ)
        for ((originStopId, originWalk) in validOriginWalks) {
            val boardings = boardingsByStopId[originStopId].orEmpty()
            for (ref in boardings) {
                val dir = directions[ref.dirIdx]
                val wait = dir.waitSeconds
                val total = originWalk.seconds + wait
                val stateKey = packState(ref.dirIdx, ref.visitIdx, transfers = 0)
                val prevBest = bestCost[stateKey]
                if (prevBest == null || total < prevBest - EPSILON) {
                    bestCost[stateKey] = total
                    queue += QueueNode(
                        dirIdx = ref.dirIdx,
                        visitIdx = ref.visitIdx,
                        transfersUsed = 0,
                        totalSeconds = total,
                        walkMeters = originWalk.meters,
                        originWalk = originWalk,
                        firstLeg = null,
                        transferWalk = null,
                        boardVisitIdx = ref.visitIdx
                    )
                }
            }
        }

        // 2. Dijkstra có trạng thái trên (dirIdx, visitIdx, transfersUsed)
        while (queue.isNotEmpty()) {
            val node = queue.poll() ?: break
            val stateKey = packState(node.dirIdx, node.visitIdx, node.transfersUsed)
            val recorded = bestCost[stateKey]
            if (recorded != null && node.totalSeconds > recorded + EPSILON) continue

            val dir = directions[node.dirIdx]
            val currentStopId = dir.stopIds[node.visitIdx]
            val boardStopId = dir.stopIds[node.boardVisitIdx]
            val hasRidden = node.visitIdx > node.boardVisitIdx

            // 2a. Cạnh trạm xuống cuối → điểm đến
            if (hasRidden && currentStopId != boardStopId) {
                val destWalk = validDestWalks[currentStopId]
                if (destWalk != null) {
                    val legRide = RideSlice(
                        dirIdx = node.dirIdx,
                        boardVisitIdx = node.boardVisitIdx,
                        alightVisitIdx = node.visitIdx
                    )
                    val rideLegs = if (node.firstLeg == null) {
                        listOf(legRide)
                    } else {
                        listOf(node.firstLeg, legRide)
                    }
                    candidates += CandidatePlan(
                        originWalk = node.originWalk,
                        rides = rideLegs,
                        transferWalk = node.transferWalk,
                        destWalk = destWalk,
                        totalSecondsDouble = node.totalSeconds + destWalk.seconds,
                        walkMeters = node.walkMeters + destWalk.meters,
                        transferCount = node.transfersUsed
                    )
                }
            }

            // 2b. Cạnh đi tiếp trên cùng một chiều tuyến theo thứ tự tăng StationOrder (visitIdx + 1)
            val nextVisitIdx = node.visitIdx + 1
            if (nextVisitIdx < dir.stopIds.size) {
                val segSeconds = dir.cumulativeSeconds[nextVisitIdx] - dir.cumulativeSeconds[node.visitIdx]
                val nextTotal = node.totalSeconds + segSeconds
                val nextKey = packState(node.dirIdx, nextVisitIdx, node.transfersUsed)
                val prevBest = bestCost[nextKey]
                if (prevBest == null || nextTotal < prevBest - EPSILON) {
                    bestCost[nextKey] = nextTotal
                    queue += node.copy(
                        visitIdx = nextVisitIdx,
                        totalSeconds = nextTotal
                    )
                }
            }

            // 2c. Cạnh chuyển tuyến (xuống tuyến hiện tại để lên một chiều tuyến khác)
            if (node.transfersUsed < config.maxTransfers && hasRidden && currentStopId != boardStopId) {
                val firstLegSlice = RideSlice(
                    dirIdx = node.dirIdx,
                    boardVisitIdx = node.boardVisitIdx,
                    alightVisitIdx = node.visitIdx
                )
                val currentStop = stopsById.getValue(currentStopId)

                // Cùng StationId: chi phí đi bộ = 0, không gọi WalkRouteProvider.
                val sameStopTargets = leg2BoardingsByStop[currentStopId].orEmpty()
                for (ref in sameStopTargets) {
                    if (ref.dirIdx == node.dirIdx) continue
                    val nextDir = directions[ref.dirIdx]
                    val nextTotal = node.totalSeconds + nextDir.waitSeconds
                    val nextKey = packState(ref.dirIdx, ref.visitIdx, node.transfersUsed + 1)
                    val prevBest = bestCost[nextKey]
                    if (prevBest == null || nextTotal < prevBest - EPSILON) {
                        bestCost[nextKey] = nextTotal
                        queue += QueueNode(
                            dirIdx = ref.dirIdx,
                            visitIdx = ref.visitIdx,
                            transfersUsed = node.transfersUsed + 1,
                            totalSeconds = nextTotal,
                            walkMeters = node.walkMeters,
                            originWalk = node.originWalk,
                            firstLeg = firstLegSlice,
                            transferWalk = null,
                            boardVisitIdx = ref.visitIdx
                        )
                    }
                }

                // Khác StationId: chỉ xét các cặp có chim bay <= maxTransferWalkMeters để tránh gọi mạng dư.
                if (config.maxTransferWalkMeters > 0) {
                    val nearbyTargets = leg2StopIndex.nearby(
                        center = currentStop.location,
                        radiusMeters = config.maxTransferWalkMeters.toDouble()
                    )
                    for (targetStop in nearbyTargets) {
                        if (targetStop.id == currentStopId) continue
                        val transferWalk = walkSession.get(currentStop.location, targetStop.location)
                            ?: continue
                        if (transferWalk.meters > config.maxTransferWalkMeters + EPSILON) continue

                        val targetBoardings = leg2BoardingsByStop[targetStop.id].orEmpty()
                        for (ref in targetBoardings) {
                            if (ref.dirIdx == node.dirIdx) continue
                            val nextDir = directions[ref.dirIdx]
                            val nextTotal = node.totalSeconds + transferWalk.seconds + nextDir.waitSeconds
                            val nextKey = packState(ref.dirIdx, ref.visitIdx, node.transfersUsed + 1)
                            val prevBest = bestCost[nextKey]
                            if (prevBest == null || nextTotal < prevBest - EPSILON) {
                                bestCost[nextKey] = nextTotal
                                queue += QueueNode(
                                    dirIdx = ref.dirIdx,
                                    visitIdx = ref.visitIdx,
                                    transfersUsed = node.transfersUsed + 1,
                                    totalSeconds = nextTotal,
                                    walkMeters = node.walkMeters + transferWalk.meters,
                                    originWalk = node.originWalk,
                                    firstLeg = firstLegSlice,
                                    transferWalk = transferWalk,
                                    boardVisitIdx = ref.visitIdx
                                )
                            }
                        }
                    }
                }
            }
        }

        if (candidates.isEmpty()) {
            return if (walkSession.sawServiceError) PlanResult.WalkUnavailable else PlanResult.NoRoute
        }

        val finalPlans = dedupeAndRank(candidates, originLatLng, destLatLng)
        return if (finalPlans.isEmpty()) {
            if (walkSession.sawServiceError) PlanResult.WalkUnavailable else PlanResult.NoRoute
        } else {
            PlanResult.Ready(finalPlans)
        }
    }

    private fun buildLeg2Boardings(destStopIds: Set<Int>): Map<Int, List<VisitRef>> {
        val result = HashMap<Int, MutableList<VisitRef>>()
        for (dirIdx in directions.indices) {
            val stopIds = directions[dirIdx].stopIds
            var lastDestIdx = -1
            for (i in stopIds.lastIndex downTo 1) {
                if (stopIds[i] in destStopIds) {
                    lastDestIdx = i
                    break
                }
            }
            if (lastDestIdx <= 0) continue
            for (v in 0 until lastDestIdx) {
                result.getOrPut(stopIds[v]) { mutableListOf() } += VisitRef(dirIdx, v)
            }
        }
        return result
    }

    private fun dedupeAndRank(
        candidates: List<CandidatePlan>,
        originLatLng: LatLng,
        destLatLng: LatLng
    ): List<Plan> {
        val comparator = compareBy<CandidatePlan>(
            { it.transferCount },
            { it.totalSecondsDouble },
            { it.walkMeters }
        )

        // 1. Gom theo khoá (danh sách trạm lên/xuống theo thứ tự, danh sách tuyến theo thứ tự).
        val byExactKey = HashMap<PlanKey, CandidatePlan>()
        for (candidate in candidates) {
            val key = candidate.key(directions)
            val existing = byExactKey[key]
            if (existing == null || comparator.compare(candidate, existing) < 0) {
                byExactKey[key] = candidate
            }
        }

        val sorted = byExactKey.values.sortedWith(comparator)

        // 2. Loại các biến thể cùng chuỗi tuyến chỉ lệch dưới 50 m tổng quãng đường đi bộ
        //    so với phương án tốt hơn đã giữ (không loại nhầm các tuyến hoàn toàn khác nhau).
        val kept = mutableListOf<CandidatePlan>()
        val walkDedupeThreshold = config.transferPenaltyWalkDedupeMeters.toDouble()
        for (candidate in sorted) {
            val routeIds = candidate.routeIds(directions)
            val isNearDuplicate = kept.any { other ->
                other.transferCount == candidate.transferCount &&
                    other.routeIds(directions) == routeIds &&
                    kotlin.math.abs(other.walkMeters - candidate.walkMeters) < walkDedupeThreshold
            }
            if (!isNearDuplicate) {
                kept += candidate
                if (kept.size == config.maxPlans) break
            }
        }

        return kept.map { materializePlan(it, originLatLng, destLatLng) }
    }

    private fun materializePlan(
        candidate: CandidatePlan,
        originLatLng: LatLng,
        destLatLng: LatLng
    ): Plan {
        val legs = mutableListOf<Leg>()
        val firstDir = directions[candidate.rides.first().dirIdx]
        val firstBoardLocation = firstDir.stopLocations[candidate.rides.first().boardVisitIdx]

        if (candidate.originWalk.meters > 0.0 || !isSameWalkPoint(originLatLng, firstBoardLocation)) {
            legs += Leg.Walk(
                from = originLatLng,
                to = firstBoardLocation,
                geometry = candidate.originWalk.geometry,
                meters = candidate.originWalk.meters,
                seconds = candidate.originWalk.seconds.roundToInt()
            )
        }

        val rideFares = mutableListOf<FareStatus>()
        var anyEstimated = false

        for ((index, slice) in candidate.rides.withIndex()) {
            val dir = directions[slice.dirIdx]
            val boardStopId = dir.stopIds[slice.boardVisitIdx]
            val alightStopId = dir.stopIds[slice.alightVisitIdx]
            val geometry = buildRideGeometry(dir, slice.boardVisitIdx, slice.alightVisitIdx)
            val rideSeconds = dir.cumulativeSeconds[slice.alightVisitIdx] -
                dir.cumulativeSeconds[slice.boardVisitIdx]
            val rideDistanceMeters = dir.cumulativeMeters[slice.alightVisitIdx] -
                dir.cumulativeMeters[slice.boardVisitIdx]
            val hasEstimatedSegment =
                dir.estimatedPrefixCount[slice.alightVisitIdx] -
                    dir.estimatedPrefixCount[slice.boardVisitIdx] > 0
            val estimated = hasEstimatedSegment || dir.waitEstimated
            if (estimated) anyEstimated = true
            rideFares += dir.fare

            legs += Leg.Ride(
                routeId = dir.routeId,
                directionId = dir.id,
                boardStationId = boardStopId,
                alightStationId = alightStopId,
                stopCount = slice.alightVisitIdx - slice.boardVisitIdx,
                geometry = geometry,
                estimated = estimated,
                fare = dir.fare,
                seconds = rideSeconds.roundToInt(),
                waitSeconds = dir.waitSeconds.roundToInt(),
                distanceMeters = rideDistanceMeters
            )

            if (index == 0 && candidate.rides.size > 1 && candidate.transferWalk != null) {
                val nextSlice = candidate.rides[1]
                val nextDir = directions[nextSlice.dirIdx]
                legs += Leg.Walk(
                    from = dir.stopLocations[slice.alightVisitIdx],
                    to = nextDir.stopLocations[nextSlice.boardVisitIdx],
                    geometry = candidate.transferWalk.geometry,
                    meters = candidate.transferWalk.meters,
                    seconds = candidate.transferWalk.seconds.roundToInt()
                )
            }
        }

        val lastSlice = candidate.rides.last()
        val lastAlightLocation = directions[lastSlice.dirIdx].stopLocations[lastSlice.alightVisitIdx]
        if (candidate.destWalk.meters > 0.0 || !isSameWalkPoint(lastAlightLocation, destLatLng)) {
            legs += Leg.Walk(
                from = lastAlightLocation,
                to = destLatLng,
                geometry = candidate.destWalk.geometry,
                meters = candidate.destWalk.meters,
                seconds = candidate.destWalk.seconds.roundToInt()
            )
        }

        return Plan(
            legs = legs,
            totalSeconds = candidate.totalSecondsDouble.roundToInt(),
            transferCount = candidate.transferCount,
            walkMeters = candidate.walkMeters,
            fare = summarizeFares(rideFares),
            estimated = anyEstimated
        )
    }

    private fun buildRideGeometry(
        dir: GraphDirection,
        boardVisitIdx: Int,
        alightVisitIdx: Int
    ): List<LatLng> {
        val points = mutableListOf<LatLng>()
        for (i in boardVisitIdx + 1..alightVisitIdx) {
            val seg = dir.segmentGeometries[i]
            for (pt in seg) {
                if (points.isEmpty() || points.last() != pt) {
                    points += pt
                }
            }
        }
        return points
    }

    private fun buildGraphDirection(
        direction: RouteDirection,
        route: Route,
        speedMs: Double
    ): GraphDirection {
        val visits = direction.visits
        val count = visits.size
        val stopIds = IntArray(count)
        val stopLocations = Array(count) { LatLng(0.0, 0.0) }
        val segmentGeometries = Array<List<LatLng>>(count) { emptyList() }
        val cumulativeMeters = DoubleArray(count)
        val cumulativeSeconds = DoubleArray(count)
        val estimatedPrefixCount = IntArray(count)

        for (i in 0 until count) {
            val visit = visits[i]
            val stop = stopsById.getValue(visit.stopId)
            stopIds[i] = visit.stopId
            stopLocations[i] = stop.location

            if (i > 0) {
                val prevVisit = visits[i - 1]
                val prevLocation = stopLocations[i - 1]
                val hasShape = !prevVisit.synthesized &&
                    !visit.synthesized &&
                    visit.segment.path.size >= 2 &&
                    visit.segment.lengthMeters.isFinite() &&
                    visit.segment.lengthMeters > 0.0
                val lengthMeters = if (hasShape) {
                    segmentGeometries[i] = visit.segment.path
                    visit.segment.lengthMeters
                } else {
                    segmentGeometries[i] = listOf(prevLocation, stop.location)
                    haversineMeters(prevLocation, stop.location) * config.missingShapeFactor
                }
                cumulativeMeters[i] = cumulativeMeters[i - 1] + lengthMeters
                cumulativeSeconds[i] = cumulativeSeconds[i - 1] + lengthMeters / speedMs
                estimatedPrefixCount[i] = estimatedPrefixCount[i - 1] + if (hasShape) 0 else 1
            }
        }

        val (waitSeconds, waitEstimated) = when (val headway = route.headway) {
            is Headway.Minutes -> {
                val avgMinutes = (headway.minimum + headway.maximum) / 2.0
                (avgMinutes / 2.0 * 60.0) to false
            }
            is Headway.RawText, null -> (config.defaultWaitMinutes * 60.0) to true
        }

        return GraphDirection(
            id = direction.id,
            routeId = direction.routeId,
            fare = route.fare,
            waitSeconds = waitSeconds,
            waitEstimated = waitEstimated,
            stopIds = stopIds,
            stopLocations = stopLocations,
            segmentGeometries = segmentGeometries,
            cumulativeMeters = cumulativeMeters,
            cumulativeSeconds = cumulativeSeconds,
            estimatedPrefixCount = estimatedPrefixCount
        )
    }

    private companion object {
        const val EPSILON: Double = 1e-6

        fun packState(dirIdx: Int, visitIdx: Int, transfers: Int): Long =
            (transfers.toLong() shl 40) or (dirIdx.toLong() shl 20) or visitIdx.toLong()
    }
}

private fun WalkErrorKind.isServiceFailure(): Boolean = this != WalkErrorKind.NoRoute

private data class VisitRef(val dirIdx: Int, val visitIdx: Int)

private data class WalkInfo(
    val geometry: List<LatLng>,
    val meters: Double,
    val seconds: Double
) {
    fun reversed(from: LatLng, to: LatLng): WalkInfo = WalkInfo(
        geometry = if (geometry.size >= 2) geometry.asReversed() else listOf(from, to),
        meters = meters,
        seconds = seconds
    )
}

private class WalkSession(private val provider: WalkRouteProvider) {
    private val cache = HashMap<Pair<LatLng, LatLng>, WalkInfo?>()
    var sawServiceError: Boolean = false

    suspend fun get(from: LatLng, to: LatLng): WalkInfo? {
        val key = from to to
        if (cache.containsKey(key)) return cache[key]
        val info = when (val result = provider.route(from, to)) {
            is WalkResult.Ok -> WalkInfo(
                geometry = result.geometry,
                meters = result.distanceMeters,
                seconds = result.durationSeconds.toDouble()
            )
            is WalkResult.Error -> {
                if (result.kind.isServiceFailure()) sawServiceError = true
                null
            }
        }
        cache[key] = info
        return info
    }
}

private class GraphDirection(
    val id: String,
    val routeId: Int,
    val fare: FareStatus,
    val waitSeconds: Double,
    val waitEstimated: Boolean,
    val stopIds: IntArray,
    val stopLocations: Array<LatLng>,
    val segmentGeometries: Array<List<LatLng>>,
    val cumulativeMeters: DoubleArray,
    val cumulativeSeconds: DoubleArray,
    val estimatedPrefixCount: IntArray
)

private data class RideSlice(
    val dirIdx: Int,
    val boardVisitIdx: Int,
    val alightVisitIdx: Int
)

private data class QueueNode(
    val dirIdx: Int,
    val visitIdx: Int,
    val transfersUsed: Int,
    val totalSeconds: Double,
    val walkMeters: Double,
    val originWalk: WalkInfo,
    val firstLeg: RideSlice?,
    val transferWalk: WalkInfo?,
    val boardVisitIdx: Int
)

private data class PlanKey(
    val stationIds: List<Int>,
    val routeIds: List<Int>
)

private class CandidatePlan(
    val originWalk: WalkInfo,
    val rides: List<RideSlice>,
    val transferWalk: WalkInfo?,
    val destWalk: WalkInfo,
    val totalSecondsDouble: Double,
    val walkMeters: Double,
    val transferCount: Int
) {
    fun routeIds(directions: List<GraphDirection>): List<Int> =
        rides.map { directions[it.dirIdx].routeId }

    fun key(directions: List<GraphDirection>): PlanKey {
        val stations = mutableListOf<Int>()
        for (slice in rides) {
            val dir = directions[slice.dirIdx]
            stations += dir.stopIds[slice.boardVisitIdx]
            stations += dir.stopIds[slice.alightVisitIdx]
        }
        return PlanKey(stations, routeIds(directions))
    }
}

private class SpatialGrid(stops: List<Stop>, cellMeters: Double) {
    private val latStep = cellMeters / 111_320.0
    private val lngStep = cellMeters / (111_320.0 * cos(Math.toRadians(10.8)).coerceAtLeast(0.1))
    private val buckets: Map<Long, List<Stop>>

    init {
        val map = HashMap<Long, MutableList<Stop>>()
        for (stop in stops) {
            val key = bucketKey(cellLat(stop.location.latitude), cellLng(stop.location.longitude))
            map.getOrPut(key) { mutableListOf() } += stop
        }
        buckets = map
    }

    fun nearby(center: LatLng, radiusMeters: Double): List<Stop> {
        val latRadiusCells = ceil((radiusMeters / 111_320.0) / latStep).toInt() + 1
        val cosLat = cos(Math.toRadians(center.latitude)).coerceAtLeast(0.1)
        val lngRadiusCells = ceil((radiusMeters / (111_320.0 * cosLat)) / lngStep).toInt() + 1
        val cLat = cellLat(center.latitude)
        val cLng = cellLng(center.longitude)
        val matches = mutableListOf<Stop>()
        for (dLat in -latRadiusCells..latRadiusCells) {
            for (dLng in -lngRadiusCells..lngRadiusCells) {
                val bucket = buckets[bucketKey(cLat + dLat, cLng + dLng)] ?: continue
                for (stop in bucket) {
                    if (haversineMeters(center, stop.location) <= radiusMeters + 1e-6) {
                        matches += stop
                    }
                }
            }
        }
        return matches
    }

    private fun cellLat(lat: Double): Int = floor(lat / latStep).toInt()
    private fun cellLng(lng: Double): Int = floor(lng / lngStep).toInt()
    private fun bucketKey(latCell: Int, lngCell: Int): Long =
        (latCell.toLong() shl 32) or (lngCell.toLong() and 0xffffffffL)
}
