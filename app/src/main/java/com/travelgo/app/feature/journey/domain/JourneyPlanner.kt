package com.travelgo.app.feature.journey.domain

import com.travelgo.app.core.domain.NearbyStop
import com.travelgo.app.core.domain.nearbyStops
import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.Route
import com.travelgo.app.core.model.RouteDirection
import com.travelgo.app.core.model.Stop
import com.travelgo.app.core.model.haversineMeters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.util.PriorityQueue
import kotlin.math.roundToInt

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
        val searchContext = SearchContext(
            originLatLng = originLatLng,
            destLatLng = destLatLng,
            walkableOriginCandidates = walkableOriginCandidates,
            walkableDestCandidates = walkableDestCandidates,
            effectiveMaxTransfers = effectiveMaxTransfers,
            lastLegBoardingsByStop = lastLegBoardingsByStop,
            preLastLegBoardingsByStop = preLastLegBoardingsByStop,
            lastLegStopGrid = lastLegStopGrid,
            walkSession = walkSession
        )

        var lastRankedCandidates: List<CandidatePlan> = emptyList()

        repeat(MAX_VERIFICATION_ROUNDS) {
            val rankedCandidates = runOptimisticDijkstra(searchContext)
            lastRankedCandidates = rankedCandidates

            if (rankedCandidates.isEmpty()) {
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

    private fun runOptimisticDijkstra(context: SearchContext): List<CandidatePlan> {
        val originWalks = resolveEndWalks(
            candidates = context.walkableOriginCandidates,
            anchor = context.originLatLng,
            reverseGeometry = false,
            walkSession = context.walkSession
        )
        val destWalks = resolveEndWalks(
            candidates = context.walkableDestCandidates,
            anchor = context.destLatLng,
            reverseGeometry = true,
            walkSession = context.walkSession
        )
        if (originWalks.isEmpty() || destWalks.isEmpty()) return emptyList()

        val dijkstra = DijkstraState(
            targetPoolSize = config.maxPlans + CANDIDATE_BACKUP_SLOTS,
            destWalks = destWalks
        )
        val firstLegBoardings = if (context.effectiveMaxTransfers == 0) {
            context.lastLegBoardingsByStop
        } else {
            boardingsByStopId
        }
        seedInitialBoardings(originWalks, firstLegBoardings, dijkstra)

        while (dijkstra.queue.isNotEmpty()) {
            val node = dijkstra.queue.poll() ?: break

            if (node.transfersUsed > dijkstra.currentTransferTier) {
                val keptSoFar = dedupeAndRankCandidates(dijkstra.candidates, limit = dijkstra.targetPoolSize)
                if (keptSoFar.size >= dijkstra.targetPoolSize) break
                if (keptSoFar.size >= config.maxPlans && keptSoFar.all { it.unverifiedPairs.isEmpty() }) break
                dijkstra.currentTransferTier = node.transfersUsed
                dijkstra.tierCutoffSeconds = null
            }

            val cutoff = dijkstra.tierCutoffSeconds
            if (cutoff != null && node.totalSeconds > cutoff + EPSILON) continue

            val stateKey = packState(node.dirIdx, node.visitIdx, node.transfersUsed)
            val recorded = dijkstra.bestCost[stateKey]
            if (recorded != null && node.totalSeconds > recorded + EPSILON) continue

            val dir = directions[node.dirIdx]
            val currentStopId = dir.stopIds[node.visitIdx]
            val canAlight = node.visitIdx > node.boardVisitIdx && currentStopId != dir.stopIds[node.boardVisitIdx]

            if (canAlight) {
                relaxDestinationEdge(node, currentStopId, dijkstra)
            }
            relaxContinueOnDirection(node, dir, dijkstra)
            if (canAlight && node.transfersUsed < context.effectiveMaxTransfers) {
                relaxTransferEdges(node, currentStopId, context, dijkstra)
            }
        }

        return dedupeAndRankCandidates(dijkstra.candidates, limit = dijkstra.targetPoolSize)
    }

    private fun resolveEndWalks(
        candidates: List<NearbyStop>,
        anchor: LatLng,
        reverseGeometry: Boolean,
        walkSession: LazyWalkSession
    ): HashMap<Int, ResolvedWalk> {
        val result = HashMap<Int, ResolvedWalk>()
        for (candidate in candidates) {
            val stop = candidate.stop
            val resolved = walkSession.lookupEndWalk(
                from = anchor,
                to = stop.location,
                straightMeters = candidate.meters,
                maxWalkMeters = config.maxEndWalkMeters,
                reverseGeometry = reverseGeometry
            ) ?: continue
            result[stop.id] = resolved
        }
        return result
    }

    private fun seedInitialBoardings(
        originWalks: Map<Int, ResolvedWalk>,
        firstLegBoardings: Map<Int, List<VisitRef>>,
        dijkstra: DijkstraState
    ) {
        for ((originStopId, originWalk) in originWalks) {
            val boardings = firstLegBoardings[originStopId].orEmpty()
            for (ref in boardings) {
                val dir = directions[ref.dirIdx]
                val total = originWalk.seconds + dir.waitSeconds
                val stateKey = packState(ref.dirIdx, ref.visitIdx, transfers = 0)
                enqueueIfImproved(stateKey, total, dijkstra) {
                    QueueNode(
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
    }

    private fun relaxDestinationEdge(
        node: QueueNode,
        currentStopId: Int,
        dijkstra: DijkstraState
    ) {
        val destWalk = dijkstra.destWalks[currentStopId] ?: return
        val lastRide = RideSlice(
            dirIdx = node.dirIdx,
            boardVisitIdx = node.boardVisitIdx,
            alightVisitIdx = node.visitIdx
        )
        val rides = if (node.prevRides.isEmpty()) listOf(lastRide) else node.prevRides + lastRide
        val missingPairs = buildList {
            node.originWalk.unverifiedPair?.let(::add)
            node.transferWalks.forEach { it?.unverifiedPair?.let(::add) }
            destWalk.unverifiedPair?.let(::add)
        }
        dijkstra.candidates += CandidatePlan(
            originWalk = node.originWalk,
            rides = rides,
            transferWalks = node.transferWalks,
            destWalk = destWalk,
            totalSecondsDouble = node.totalSeconds + destWalk.seconds,
            walkMeters = node.walkMeters + destWalk.meters,
            transferCount = node.transfersUsed,
            unverifiedPairs = missingPairs
        )
        if (dijkstra.candidates.size >= dijkstra.targetPoolSize) {
            val kept = dedupeAndRankCandidates(dijkstra.candidates, limit = dijkstra.targetPoolSize)
            if (kept.size >= dijkstra.targetPoolSize && kept.last().transferCount == dijkstra.currentTransferTier) {
                dijkstra.tierCutoffSeconds = kept.last().totalSecondsDouble
            }
        }
    }

    private fun relaxContinueOnDirection(
        node: QueueNode,
        dir: GraphDirection,
        dijkstra: DijkstraState
    ) {
        val nextVisitIdx = node.visitIdx + 1
        if (nextVisitIdx >= dir.stopIds.size) return
        val segSeconds = dir.cumulativeSeconds[nextVisitIdx] - dir.cumulativeSeconds[node.visitIdx]
        val nextTotal = node.totalSeconds + segSeconds
        val nextKey = packState(node.dirIdx, nextVisitIdx, node.transfersUsed)
        enqueueIfImproved(nextKey, nextTotal, dijkstra) {
            node.copy(
                visitIdx = nextVisitIdx,
                totalSeconds = nextTotal
            )
        }
    }

    private fun relaxTransferEdges(
        node: QueueNode,
        currentStopId: Int,
        context: SearchContext,
        dijkstra: DijkstraState
    ) {
        val nextTransfers = node.transfersUsed + 1
        val remainingAfterThis = context.effectiveMaxTransfers - nextTransfers
        val targetBoardingsMap = when (remainingAfterThis) {
            0 -> context.lastLegBoardingsByStop
            1 -> context.preLastLegBoardingsByStop
            else -> boardingsByStopId
        }
        val finishedRide = RideSlice(
            dirIdx = node.dirIdx,
            boardVisitIdx = node.boardVisitIdx,
            alightVisitIdx = node.visitIdx
        )
        val updatedRides = if (node.prevRides.isEmpty()) listOf(finishedRide) else node.prevRides + finishedRide

        relaxSameStopTransfers(
            node = node,
            currentStopId = currentStopId,
            nextTransfers = nextTransfers,
            updatedRides = updatedRides,
            targetBoardingsMap = targetBoardingsMap,
            dijkstra = dijkstra
        )

        if (config.maxTransferWalkMeters > 0) {
            relaxWalkTransfers(
                node = node,
                currentStopId = currentStopId,
                nextTransfers = nextTransfers,
                remainingAfterThis = remainingAfterThis,
                updatedRides = updatedRides,
                targetBoardingsMap = targetBoardingsMap,
                context = context,
                dijkstra = dijkstra
            )
        }
    }

    private fun relaxSameStopTransfers(
        node: QueueNode,
        currentStopId: Int,
        nextTransfers: Int,
        updatedRides: List<RideSlice>,
        targetBoardingsMap: Map<Int, List<VisitRef>>,
        dijkstra: DijkstraState
    ) {
        val sameStopTargets = targetBoardingsMap[currentStopId].orEmpty()
        for (ref in sameStopTargets) {
            if (isRouteAlreadyUsed(ref.dirIdx, updatedRides)) continue
            val nextDir = directions[ref.dirIdx]
            val nextTotal = node.totalSeconds + nextDir.waitSeconds
            val nextKey = packState(ref.dirIdx, ref.visitIdx, nextTransfers)
            enqueueIfImproved(nextKey, nextTotal, dijkstra) {
                QueueNode(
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
    }

    private fun relaxWalkTransfers(
        node: QueueNode,
        currentStopId: Int,
        nextTransfers: Int,
        remainingAfterThis: Int,
        updatedRides: List<RideSlice>,
        targetBoardingsMap: Map<Int, List<VisitRef>>,
        context: SearchContext,
        dijkstra: DijkstraState
    ) {
        val currentStop = stopsById.getValue(currentStopId)
        val nearbyTargets = if (remainingAfterThis == 0) {
            context.nearbyLastLegCache.getOrPut(currentStopId) {
                context.lastLegStopGrid.nearby(
                    center = currentStop.location,
                    radiusMeters = config.maxTransferWalkMeters.toDouble()
                )
            }
        } else {
            context.nearbyAllCache.getOrPut(currentStopId) {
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
            val transferWalk = context.walkSession.lookupTransferWalk(
                from = currentStop.location,
                to = targetStop.location,
                maxWalkMeters = config.maxTransferWalkMeters
            ) ?: continue

            for (ref in targetBoardings) {
                if (isRouteAlreadyUsed(ref.dirIdx, updatedRides)) continue
                val nextDir = directions[ref.dirIdx]
                val nextTotal = node.totalSeconds + transferWalk.seconds + nextDir.waitSeconds
                val nextKey = packState(ref.dirIdx, ref.visitIdx, nextTransfers)
                enqueueIfImproved(nextKey, nextTotal, dijkstra) {
                    QueueNode(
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

    private inline fun enqueueIfImproved(
        stateKey: Long,
        nextTotalSeconds: Double,
        dijkstra: DijkstraState,
        createNode: () -> QueueNode
    ) {
        val prevBest = dijkstra.bestCost[stateKey]
        if (prevBest == null || nextTotalSeconds < prevBest - EPSILON) {
            dijkstra.bestCost[stateKey] = nextTotalSeconds
            dijkstra.queue += createNode()
        }
    }

    private class SearchContext(
        val originLatLng: LatLng,
        val destLatLng: LatLng,
        val walkableOriginCandidates: List<NearbyStop>,
        val walkableDestCandidates: List<NearbyStop>,
        val effectiveMaxTransfers: Int,
        val lastLegBoardingsByStop: Map<Int, List<VisitRef>>,
        val preLastLegBoardingsByStop: Map<Int, List<VisitRef>>,
        val lastLegStopGrid: SpatialGrid,
        val walkSession: LazyWalkSession,
        val nearbyAllCache: HashMap<Int, List<Stop>> = HashMap(),
        val nearbyLastLegCache: HashMap<Int, List<Stop>> = HashMap()
    )

    private class DijkstraState(
        val targetPoolSize: Int,
        val destWalks: Map<Int, ResolvedWalk>,
        val queue: PriorityQueue<QueueNode> = PriorityQueue(
            compareBy<QueueNode>({ it.transfersUsed }, { it.totalSeconds }, { it.walkMeters })
        ),
        val bestCost: HashMap<Long, Double> = HashMap(),
        val candidates: MutableList<CandidatePlan> = mutableListOf(),
        var currentTransferTier: Int = 0,
        var tierCutoffSeconds: Double? = null
    )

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
