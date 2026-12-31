package com.travelgo.app.feature.journey.domain

import com.travelgo.app.core.domain.haversineMeters
import com.travelgo.app.core.domain.nearbyStops
import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.Route
import com.travelgo.app.core.model.RouteDirection
import com.travelgo.app.core.model.Stop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.util.PriorityQueue
import kotlin.math.roundToInt

/**
 * Thuật toán tìm đường xe buýt A→B thuần Kotlin bằng Dijkstra có trạng thái (`ADR-0001`)
 * kết hợp kiểm chứng đi bộ lười theo kiểu Lazy A* để chỉ gọi mạng cho đúng các đoạn đi bộ
 * xuất hiện trong nhóm phương án tiềm năng nhất (1–2 đợt gọi song song).
 * Hỗ trợ tối đa 1 đến 3 tuyến xe buýt (`maxTransfers` = 0, 1 hoặc 2).
 */
class JourneyPlanner(
    data: BaselineData,
    private val walk: WalkRouteProvider,
    val config: PlanningConfig = PlanningConfig()
) : RoutePlanner {
    private val stopsById: Map<Int, Stop> = data.stops.associateBy { it.id }
    private val routesById: Map<Int, Route> = data.routes.associateBy { it.id }

    private val directions: List<GraphDirection>
    private val boardingsByStopId: Map<Int, List<VisitRef>>
    private val activeStops: List<Stop>
    private val allStopsGrid: SpatialGrid

    init {
        val speedMs = config.speedMetersPerSecond
        val builtDirections = mutableListOf<GraphDirection>()
        val boardingMap = HashMap<Int, MutableList<VisitRef>>()
        val activeStopIds = HashSet<Int>()

        for (direction in data.directions) {
            val route = routesById[direction.routeId] ?: continue
            if (direction.visits.size < 2) continue
            val dirIdx = builtDirections.size
            val graphDir = buildGraphDirection(direction, route, speedMs)
            builtDirections += graphDir

            for (visitIdx in graphDir.stopIds.indices) {
                val stopId = graphDir.stopIds[visitIdx]
                activeStopIds += stopId
                if (visitIdx < graphDir.stopIds.lastIndex) {
                    boardingMap.getOrPut(stopId) { mutableListOf() } += VisitRef(dirIdx, visitIdx)
                }
            }
        }

        directions = builtDirections
        boardingsByStopId = boardingMap
        activeStops = activeStopIds.mapNotNull { stopsById[it] }
        allStopsGrid = SpatialGrid(
            stops = activeStops,
            cellMeters = (config.maxTransferWalkMeters.coerceAtLeast(100)) * 1.25
        )
    }

    override suspend fun plan(origin: PlacePoint, destination: PlacePoint): PlanResult =
        plan(origin, destination, config.maxTransfers)

    override suspend fun plan(
        origin: PlacePoint,
        destination: PlacePoint,
        maxTransfers: Int
    ): PlanResult {
        val effectiveMaxTransfers = maxTransfers.coerceAtLeast(0)
        val originLatLng = LatLng(origin.lat, origin.lng)
        val destLatLng = LatLng(destination.lat, destination.lng)

        val originCandidates = nearbyStops(activeStops, originLatLng, config.candidateRadiusMeters)
            .take(config.topStops)
        if (originCandidates.isEmpty()) return PlanResult.OriginTooFar

        val destCandidates = nearbyStops(activeStops, destLatLng, config.candidateRadiusMeters)
            .take(config.topStops)
        if (destCandidates.isEmpty()) return PlanResult.DestinationTooFar

        if (isSameWalkPoint(originLatLng, destLatLng)) return PlanResult.NoRoute

        val walkableOriginCandidates = originCandidates.filter {
            it.meters <= config.maxEndWalkMeters + EPSILON
        }
        val walkableDestCandidates = destCandidates.filter {
            it.meters <= config.maxEndWalkMeters + EPSILON
        }
        if (walkableOriginCandidates.isEmpty() || walkableDestCandidates.isEmpty()) {
            return PlanResult.NoRoute
        }

        val destStopIds = walkableDestCandidates.mapTo(HashSet()) { it.stop.id }
        val lastLegBoardingsByStop = buildLastLegBoardings(destStopIds)
        val lastLegStopGrid = SpatialGrid(
            stops = lastLegBoardingsByStop.keys.mapNotNull { stopsById[it] },
            cellMeters = (config.maxTransferWalkMeters.coerceAtLeast(100)) * 1.25
        )
        val preLastLegBoardingsByStop = if (effectiveMaxTransfers >= 2) {
            buildReachableBoardings(lastLegBoardingsByStop.keys, lastLegStopGrid)
        } else {
            emptyMap()
        }

        val walkSession = LazyWalkSession(walk)
        val nearbyAllCache = HashMap<Int, List<Stop>>()
        val nearbyLastLegCache = HashMap<Int, List<Stop>>()

        var lastRankedCandidates: List<CandidatePlan> = emptyList()

        repeat(MAX_VERIFICATION_ROUNDS) {
            val rankedCandidates = runOptimisticDijkstra(
                originLatLng = originLatLng,
                destLatLng = destLatLng,
                walkableOriginCandidates = walkableOriginCandidates,
                walkableDestCandidates = walkableDestCandidates,
                effectiveMaxTransfers = effectiveMaxTransfers,
                lastLegBoardingsByStop = lastLegBoardingsByStop,
                preLastLegBoardingsByStop = preLastLegBoardingsByStop,
                lastLegStopGrid = lastLegStopGrid,
                walkSession = walkSession,
                nearbyAllCache = nearbyAllCache,
                nearbyLastLegCache = nearbyLastLegCache
            )
            lastRankedCandidates = rankedCandidates

            if (rankedCandidates.isEmpty()) {
                // Nếu đồ thị không nối được và chưa gọi mạng lần nào, kiểm tra 1 đoạn đi bộ gần nhất
                // để phân biệt đúng mất mạng (WalkUnavailable) với thực sự không có tuyến (NoRoute).
                if (!walkSession.hasQueriedAny) {
                    val probeStop = walkableOriginCandidates.first().stop.location
                    if (!isSameWalkPoint(originLatLng, probeStop)) {
                        walkSession.resolveBatch(listOf(originLatLng to probeStop))
                    }
                }
                return if (walkSession.sawServiceError) PlanResult.WalkUnavailable else PlanResult.NoRoute
            }

            val topWinning = rankedCandidates.take(config.maxPlans)
            val missingInWinning = collectMissingWalkPairs(topWinning)
            if (missingInWinning.isEmpty()) {
                return PlanResult.Ready(
                    topWinning.map { materializePlan(it, originLatLng, destLatLng) }
                )
            }

            val batch = LinkedHashSet<Pair<LatLng, LatLng>>()
            for (pair in missingInWinning) {
                batch += pair
                if (batch.size >= MAX_WALK_BATCH_SIZE) break
            }
            if (batch.size < MAX_WALK_BATCH_SIZE) {
                for (candidate in rankedCandidates.drop(config.maxPlans)) {
                    for (pair in candidate.unverifiedPairs) {
                        batch += pair
                        if (batch.size >= MAX_WALK_BATCH_SIZE) break
                    }
                    if (batch.size >= MAX_WALK_BATCH_SIZE) break
                }
            }

            walkSession.resolveBatch(batch.toList())
        }

        val fullyVerified = lastRankedCandidates
            .filter { it.unverifiedPairs.isEmpty() }
            .take(config.maxPlans)
        return if (fullyVerified.isNotEmpty()) {
            PlanResult.Ready(fullyVerified.map { materializePlan(it, originLatLng, destLatLng) })
        } else if (walkSession.sawServiceError) {
            PlanResult.WalkUnavailable
        } else {
            PlanResult.NoRoute
        }
    }

    private fun runOptimisticDijkstra(
        originLatLng: LatLng,
        destLatLng: LatLng,
        walkableOriginCandidates: List<com.travelgo.app.core.domain.NearbyStop>,
        walkableDestCandidates: List<com.travelgo.app.core.domain.NearbyStop>,
        effectiveMaxTransfers: Int,
        lastLegBoardingsByStop: Map<Int, List<VisitRef>>,
        preLastLegBoardingsByStop: Map<Int, List<VisitRef>>,
        lastLegStopGrid: SpatialGrid,
        walkSession: LazyWalkSession,
        nearbyAllCache: HashMap<Int, List<Stop>>,
        nearbyLastLegCache: HashMap<Int, List<Stop>>
    ): List<CandidatePlan> {
        val originWalks = HashMap<Int, ResolvedWalk>()
        for (candidate in walkableOriginCandidates) {
            val stop = candidate.stop
            val resolved = walkSession.lookupEndWalk(
                from = originLatLng,
                to = stop.location,
                straightMeters = candidate.meters,
                maxWalkMeters = config.maxEndWalkMeters,
                reverseGeometry = false
            ) ?: continue
            originWalks[stop.id] = resolved
        }

        val destWalks = HashMap<Int, ResolvedWalk>()
        for (candidate in walkableDestCandidates) {
            val stop = candidate.stop
            // Giữ đúng chiều khoá cache `(dest, stop)` và đảo chiều hình học khi materialize.
            val resolved = walkSession.lookupEndWalk(
                from = destLatLng,
                to = stop.location,
                straightMeters = candidate.meters,
                maxWalkMeters = config.maxEndWalkMeters,
                reverseGeometry = true
            ) ?: continue
            destWalks[stop.id] = resolved
        }

        if (originWalks.isEmpty() || destWalks.isEmpty()) return emptyList()

        val queue = PriorityQueue<QueueNode>(
            compareBy<QueueNode>({ it.transfersUsed }, { it.totalSeconds }, { it.walkMeters })
        )
        val bestCost = HashMap<Long, Double>()
        val candidates = mutableListOf<CandidatePlan>()
        val targetPoolSize = config.maxPlans + CANDIDATE_BACKUP_SLOTS

        val firstLegBoardingsSource = when (effectiveMaxTransfers) {
            0 -> lastLegBoardingsByStop
            1 -> boardingsByStopId
            else -> boardingsByStopId
        }

        for ((originStopId, originWalk) in originWalks) {
            val boardings = firstLegBoardingsSource[originStopId].orEmpty()
            for (ref in boardings) {
                val dir = directions[ref.dirIdx]
                val total = originWalk.seconds + dir.waitSeconds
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
                        prevRides = emptyList(),
                        transferWalks = emptyList(),
                        boardVisitIdx = ref.visitIdx
                    )
                }
            }
        }

        var currentTransferTier = 0
        var tierCutoffSeconds: Double? = null

        while (queue.isNotEmpty()) {
            val node = queue.poll() ?: break

            if (node.transfersUsed > currentTransferTier) {
                // Toàn bộ tầng transfersUsed nhỏ hơn đã duyệt xong: nếu đã đủ phương án tốt nhất thì dừng!
                val keptSoFar = dedupeAndRankCandidates(candidates, limit = targetPoolSize)
                if (keptSoFar.size >= targetPoolSize) {
                    break
                }
                if (keptSoFar.size >= config.maxPlans && keptSoFar.all { it.unverifiedPairs.isEmpty() }) {
                    break
                }
                currentTransferTier = node.transfersUsed
                tierCutoffSeconds = null
            }

            val cutoff = tierCutoffSeconds
            if (cutoff != null && node.totalSeconds > cutoff + EPSILON) {
                // Bỏ qua các nút còn lại cùng tầng chắc chắn chậm hơn top targetPoolSize đã có.
                continue
            }

            val stateKey = packState(node.dirIdx, node.visitIdx, node.transfersUsed)
            val recorded = bestCost[stateKey]
            if (recorded != null && node.totalSeconds > recorded + EPSILON) continue

            val dir = directions[node.dirIdx]
            val currentStopId = dir.stopIds[node.visitIdx]
            val boardStopId = dir.stopIds[node.boardVisitIdx]
            val hasRidden = node.visitIdx > node.boardVisitIdx

            // 2a. Cạnh trạm xuống cuối → điểm đến
            if (hasRidden && currentStopId != boardStopId) {
                val destWalk = destWalks[currentStopId]
                if (destWalk != null) {
                    val lastRide = RideSlice(
                        dirIdx = node.dirIdx,
                        boardVisitIdx = node.boardVisitIdx,
                        alightVisitIdx = node.visitIdx
                    )
                    val rides = if (node.prevRides.isEmpty()) {
                        listOf(lastRide)
                    } else {
                        node.prevRides + lastRide
                    }
                    val missingPairs = buildList {
                        node.originWalk.unverifiedPair?.let(::add)
                        node.transferWalks.forEach { it?.unverifiedPair?.let(::add) }
                        destWalk.unverifiedPair?.let(::add)
                    }
                    candidates += CandidatePlan(
                        originWalk = node.originWalk,
                        rides = rides,
                        transferWalks = node.transferWalks,
                        destWalk = destWalk,
                        totalSecondsDouble = node.totalSeconds + destWalk.seconds,
                        walkMeters = node.walkMeters + destWalk.meters,
                        transferCount = node.transfersUsed,
                        unverifiedPairs = missingPairs
                    )
                    if (candidates.size >= targetPoolSize) {
                        val kept = dedupeAndRankCandidates(candidates, limit = targetPoolSize)
                        if (kept.size >= targetPoolSize && kept.last().transferCount == currentTransferTier) {
                            tierCutoffSeconds = kept.last().totalSecondsDouble
                        }
                    }
                }
            }

            // 2b. Đi tiếp trên cùng chiều tuyến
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

            // 2c. Cạnh chuyển tuyến sang tuyến khác
            if (node.transfersUsed < effectiveMaxTransfers && hasRidden && currentStopId != boardStopId) {
                val nextTransfers = node.transfersUsed + 1
                val remainingAfterThis = effectiveMaxTransfers - nextTransfers
                val targetBoardingsMap = when (remainingAfterThis) {
                    0 -> lastLegBoardingsByStop
                    1 -> preLastLegBoardingsByStop
                    else -> boardingsByStopId
                }
                val finishedRide = RideSlice(
                    dirIdx = node.dirIdx,
                    boardVisitIdx = node.boardVisitIdx,
                    alightVisitIdx = node.visitIdx
                )
                val updatedRides = if (node.prevRides.isEmpty()) {
                    listOf(finishedRide)
                } else {
                    node.prevRides + finishedRide
                }
                val currentStop = stopsById.getValue(currentStopId)

                // Cùng trạm (StationId): chi phí đi bộ = 0, không gọi WalkRouteProvider.
                val sameStopTargets = targetBoardingsMap[currentStopId].orEmpty()
                for (ref in sameStopTargets) {
                    if (isRouteAlreadyUsed(ref.dirIdx, updatedRides)) continue
                    val nextDir = directions[ref.dirIdx]
                    val nextTotal = node.totalSeconds + nextDir.waitSeconds
                    val nextKey = packState(ref.dirIdx, ref.visitIdx, nextTransfers)
                    val prevBest = bestCost[nextKey]
                    if (prevBest == null || nextTotal < prevBest - EPSILON) {
                        bestCost[nextKey] = nextTotal
                        queue += QueueNode(
                            dirIdx = ref.dirIdx,
                            visitIdx = ref.visitIdx,
                            transfersUsed = nextTransfers,
                            totalSeconds = nextTotal,
                            walkMeters = node.walkMeters,
                            originWalk = node.originWalk,
                            prevRides = updatedRides,
                            transferWalks = node.transferWalks + null,
                            boardVisitIdx = ref.visitIdx
                        )
                    }
                }

                // Khác trạm trong ngưỡng maxTransferWalkMeters
                if (config.maxTransferWalkMeters > 0) {
                    val nearbyTargets = if (remainingAfterThis == 0) {
                        nearbyLastLegCache.getOrPut(currentStopId) {
                            lastLegStopGrid.nearby(
                                center = currentStop.location,
                                radiusMeters = config.maxTransferWalkMeters.toDouble()
                            )
                        }
                    } else {
                        nearbyAllCache.getOrPut(currentStopId) {
                            allStopsGrid.nearby(
                                center = currentStop.location,
                                radiusMeters = config.maxTransferWalkMeters.toDouble()
                            )
                        }
                    }
                    for (targetStop in nearbyTargets) {
                        if (targetStop.id == currentStopId) continue
                        val targetBoardings = targetBoardingsMap[targetStop.id].orEmpty()
                        if (targetBoardings.isEmpty()) continue
                        val transferWalk = walkSession.lookupTransferWalk(
                            from = currentStop.location,
                            to = targetStop.location,
                            maxWalkMeters = config.maxTransferWalkMeters
                        ) ?: continue

                        for (ref in targetBoardings) {
                            if (isRouteAlreadyUsed(ref.dirIdx, updatedRides)) continue
                            val nextDir = directions[ref.dirIdx]
                            val nextTotal = node.totalSeconds + transferWalk.seconds + nextDir.waitSeconds
                            val nextKey = packState(ref.dirIdx, ref.visitIdx, nextTransfers)
                            val prevBest = bestCost[nextKey]
                            if (prevBest == null || nextTotal < prevBest - EPSILON) {
                                bestCost[nextKey] = nextTotal
                                queue += QueueNode(
                                    dirIdx = ref.dirIdx,
                                    visitIdx = ref.visitIdx,
                                    transfersUsed = nextTransfers,
                                    totalSeconds = nextTotal,
                                    walkMeters = node.walkMeters + transferWalk.meters,
                                    originWalk = node.originWalk,
                                    prevRides = updatedRides,
                                    transferWalks = node.transferWalks + transferWalk,
                                    boardVisitIdx = ref.visitIdx
                                )
                            }
                        }
                    }
                }
            }
        }

        return dedupeAndRankCandidates(candidates, limit = targetPoolSize)
    }

    private fun isRouteAlreadyUsed(dirIdx: Int, rides: List<RideSlice>): Boolean {
        val targetRouteId = directions[dirIdx].routeId
        return rides.any { directions[it.dirIdx].routeId == targetRouteId }
    }

    private fun collectMissingWalkPairs(plans: List<CandidatePlan>): List<Pair<LatLng, LatLng>> {
        val missing = LinkedHashSet<Pair<LatLng, LatLng>>()
        for (plan in plans) {
            missing.addAll(plan.unverifiedPairs)
        }
        return missing.toList()
    }

    private fun buildLastLegBoardings(destStopIds: Set<Int>): Map<Int, List<VisitRef>> {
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

    private fun buildReachableBoardings(
        nextLayerStopIds: Set<Int>,
        nextLayerGrid: SpatialGrid
    ): Map<Int, List<VisitRef>> {
        if (nextLayerStopIds.isEmpty()) return emptyMap()
        val expandedTargets = HashSet<Int>(nextLayerStopIds)
        if (config.maxTransferWalkMeters > 0) {
            for (stop in activeStops) {
                if (stop.id in expandedTargets) continue
                val near = nextLayerGrid.nearby(stop.location, config.maxTransferWalkMeters.toDouble())
                if (near.isNotEmpty()) {
                    expandedTargets += stop.id
                }
            }
        }
        return buildLastLegBoardings(expandedTargets)
    }

    private fun dedupeAndRankCandidates(
        candidates: List<CandidatePlan>,
        limit: Int = config.maxPlans
    ): List<CandidatePlan> {
        val comparator = compareBy<CandidatePlan>(
            { it.transferCount },
            { it.totalSecondsDouble },
            { it.walkMeters }
        )

        val byExactKey = HashMap<PlanKey, CandidatePlan>()
        for (candidate in candidates) {
            val key = candidate.key(directions)
            val existing = byExactKey[key]
            if (existing == null || comparator.compare(candidate, existing) < 0) {
                byExactKey[key] = candidate
            }
        }

        val sorted = byExactKey.values.sortedWith(comparator)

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
                if (kept.size == limit) break
            }
        }
        return kept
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

        val rideFares = mutableListOf<Int>()

        for ((index, slice) in candidate.rides.withIndex()) {
            val dir = directions[slice.dirIdx]
            val boardStopId = dir.stopIds[slice.boardVisitIdx]
            val alightStopId = dir.stopIds[slice.alightVisitIdx]
            val geometry = buildRideGeometry(dir, slice.boardVisitIdx, slice.alightVisitIdx)
            val rideSeconds = dir.cumulativeSeconds[slice.alightVisitIdx] -
                dir.cumulativeSeconds[slice.boardVisitIdx]
            val rideDistanceMeters = dir.cumulativeMeters[slice.alightVisitIdx] -
                dir.cumulativeMeters[slice.boardVisitIdx]
            rideFares += dir.fareVnd

            legs += Leg.Ride(
                routeId = dir.routeId,
                directionId = dir.id,
                boardStationId = boardStopId,
                alightStationId = alightStopId,
                stopCount = slice.alightVisitIdx - slice.boardVisitIdx,
                geometry = geometry,
                fareVnd = dir.fareVnd,
                seconds = rideSeconds.roundToInt(),
                waitSeconds = dir.waitSeconds.roundToInt(),
                distanceMeters = rideDistanceMeters
            )

            if (index < candidate.rides.lastIndex) {
                val transferWalk = candidate.transferWalks.getOrNull(index)
                if (transferWalk != null) {
                    val nextSlice = candidate.rides[index + 1]
                    val nextDir = directions[nextSlice.dirIdx]
                    legs += Leg.Walk(
                        from = dir.stopLocations[slice.alightVisitIdx],
                        to = nextDir.stopLocations[nextSlice.boardVisitIdx],
                        geometry = transferWalk.geometry,
                        meters = transferWalk.meters,
                        seconds = transferWalk.seconds.roundToInt()
                    )
                }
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
            fare = summarizeFares(rideFares)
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

        for (i in 0 until count) {
            val visit = visits[i]
            val stop = stopsById.getValue(visit.stopId)
            stopIds[i] = visit.stopId
            stopLocations[i] = stop.location

            if (i > 0) {
                val prevLocation = stopLocations[i - 1]
                val lengthMeters = if (visit.segment.path.size >= 2 &&
                    visit.segment.lengthMeters.isFinite() &&
                    visit.segment.lengthMeters > 0.0
                ) {
                    segmentGeometries[i] = visit.segment.path
                    visit.segment.lengthMeters
                } else {
                    segmentGeometries[i] = listOf(prevLocation, stop.location)
                    haversineMeters(prevLocation, stop.location)
                }
                cumulativeMeters[i] = cumulativeMeters[i - 1] + lengthMeters
                cumulativeSeconds[i] = cumulativeSeconds[i - 1] + lengthMeters / speedMs
            }
        }

        val avgHeadwayMinutes = (route.headway.minimum + route.headway.maximum) / 2.0
        val waitSeconds = avgHeadwayMinutes / 2.0 * 60.0

        return GraphDirection(
            id = direction.id,
            routeId = direction.routeId,
            fareVnd = route.fareVnd,
            waitSeconds = waitSeconds,
            stopIds = stopIds,
            stopLocations = stopLocations,
            segmentGeometries = segmentGeometries,
            cumulativeMeters = cumulativeMeters,
            cumulativeSeconds = cumulativeSeconds
        )
    }

    private companion object {
        const val EPSILON: Double = 1e-6
        const val OPTIMISTIC_WALK_SPEED_MS: Double = 1.5
        const val CANDIDATE_BACKUP_SLOTS: Int = 3
        const val MAX_WALK_BATCH_SIZE: Int = 8
        const val MAX_VERIFICATION_ROUNDS: Int = 6

        fun packState(dirIdx: Int, visitIdx: Int, transfers: Int): Long =
            (transfers.toLong() shl 40) or (dirIdx.toLong() shl 20) or visitIdx.toLong()
    }

    private class LazyWalkSession(private val provider: WalkRouteProvider) {
        private val cache = HashMap<Pair<LatLng, LatLng>, WalkInfo?>()
        var sawServiceError: Boolean = false
        var hasQueriedAny: Boolean = false

        fun lookupEndWalk(
            from: LatLng,
            to: LatLng,
            straightMeters: Double,
            maxWalkMeters: Int,
            reverseGeometry: Boolean
        ): ResolvedWalk? {
            val key = from to to
            if (isSameWalkPoint(from, to)) {
                return ResolvedWalk(
                    geometry = listOf(if (reverseGeometry) to else from),
                    meters = 0.0,
                    seconds = 0.0,
                    unverifiedPair = null
                )
            }
            if (cache.containsKey(key)) {
                val info = cache[key] ?: return null
                if (info.meters > maxWalkMeters + EPSILON) return null
                val oriented = if (reverseGeometry) info.reversed(from = to, to = from) else info
                return ResolvedWalk(
                    geometry = oriented.geometry,
                    meters = oriented.meters,
                    seconds = oriented.seconds,
                    unverifiedPair = null
                )
            }
            return ResolvedWalk(
                geometry = if (reverseGeometry) listOf(to, from) else listOf(from, to),
                meters = straightMeters,
                seconds = straightMeters / OPTIMISTIC_WALK_SPEED_MS,
                unverifiedPair = key
            )
        }

        fun lookupTransferWalk(
            from: LatLng,
            to: LatLng,
            maxWalkMeters: Int
        ): ResolvedWalk? {
            val key = from to to
            if (isSameWalkPoint(from, to)) {
                return ResolvedWalk(
                    geometry = listOf(from),
                    meters = 0.0,
                    seconds = 0.0,
                    unverifiedPair = null
                )
            }
            if (cache.containsKey(key)) {
                val info = cache[key] ?: return null
                if (info.meters > maxWalkMeters + EPSILON) return null
                return ResolvedWalk(
                    geometry = info.geometry,
                    meters = info.meters,
                    seconds = info.seconds,
                    unverifiedPair = null
                )
            }
            val straightMeters = haversineMeters(from, to)
            if (straightMeters > maxWalkMeters + EPSILON) return null
            return ResolvedWalk(
                geometry = listOf(from, to),
                meters = straightMeters,
                seconds = straightMeters / OPTIMISTIC_WALK_SPEED_MS,
                unverifiedPair = key
            )
        }

        suspend fun resolveBatch(pairs: List<Pair<LatLng, LatLng>>) {
            val missing = pairs.filter { it !in cache }
            if (missing.isEmpty()) return
            hasQueriedAny = true
            val fetched = coroutineScope {
                missing.map { pair ->
                    async { pair to safeRoute(pair.first, pair.second) }
                }.awaitAll()
            }
            for ((pair, result) in fetched) {
                val info = when (result) {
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
                cache[pair] = info
            }
        }

        private suspend fun safeRoute(from: LatLng, to: LatLng): WalkResult = try {
            provider.route(from, to)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            WalkResult.Error(WalkErrorKind.Network)
        }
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

private data class ResolvedWalk(
    val geometry: List<LatLng>,
    val meters: Double,
    val seconds: Double,
    val unverifiedPair: Pair<LatLng, LatLng>?
)

private class GraphDirection(
    val id: String,
    val routeId: Int,
    val fareVnd: Int,
    val waitSeconds: Double,
    val stopIds: IntArray,
    val stopLocations: Array<LatLng>,
    val segmentGeometries: Array<List<LatLng>>,
    val cumulativeMeters: DoubleArray,
    val cumulativeSeconds: DoubleArray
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
    val originWalk: ResolvedWalk,
    val prevRides: List<RideSlice>,
    val transferWalks: List<ResolvedWalk?>,
    val boardVisitIdx: Int
)

private data class PlanKey(
    val stationIds: List<Int>,
    val routeIds: List<Int>
)

private class CandidatePlan(
    val originWalk: ResolvedWalk,
    val rides: List<RideSlice>,
    val transferWalks: List<ResolvedWalk?>,
    val destWalk: ResolvedWalk,
    val totalSecondsDouble: Double,
    val walkMeters: Double,
    val transferCount: Int,
    val unverifiedPairs: List<Pair<LatLng, LatLng>>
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
