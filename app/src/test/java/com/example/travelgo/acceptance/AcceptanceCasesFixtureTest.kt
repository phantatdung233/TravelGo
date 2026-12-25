package com.example.travelgo.acceptance

import com.example.travelgo.data.source.asset.AssetDataRepository
import com.example.travelgo.domain.haversineMeters
import com.example.travelgo.domain.model.BaselineData
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.domain.model.Route
import com.example.travelgo.domain.model.RouteDirection
import com.example.travelgo.domain.model.RouteGroup
import com.example.travelgo.domain.model.Stop
import com.example.travelgo.domain.model.StopVisit
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.abs

/**
 * Kiểm định độc lập fixture `acceptance/cases.json` và tài liệu `docs/qa/acceptance-cases.md`
 * trực tiếp trên dữ liệu nền `app/src/main/assets/baseline/` (không gọi `JourneyPlanner`).
 */
class AcceptanceCasesFixtureTest {

    @Test
    fun fixtureDistributionMatchesSpec() {
        assertEquals(1, fixture.schemaVersion)
        assertEquals("haversine_factor", fixture.walkModel.type)
        assertEquals(baseline.manifest.version, fixture.datasetVersion)
        assertEquals(22, fixture.cases.size)
        assertEquals(fixture.cases.size, fixture.cases.map { it.id }.distinct().size)

        val directCount = fixture.cases.count { it.category == CaseCategory.DIRECT }
        val oneTransfer = fixture.cases.filter { it.category == CaseCategory.ONE_TRANSFER }
        val sameStopCount = oneTransfer.count { it.transferType == TransferType.SAME_STOP }
        val diffStopCount = oneTransfer.count { it.transferType == TransferType.DIFFERENT_STOP }
        val noRouteCount = fixture.cases.count { it.category == CaseCategory.NO_ROUTE }
        val originTooFarCount = fixture.cases.count { it.category == CaseCategory.ORIGIN_TOO_FAR }
        val destTooFarCount = fixture.cases.count { it.category == CaseCategory.DESTINATION_TOO_FAR }

        assertEquals(12, directCount)
        assertEquals(6, oneTransfer.size)
        assertEquals(3, sameStopCount)
        assertEquals(3, diffStopCount)
        assertEquals(2, noRouteCount)
        assertEquals(1, originTooFarCount)
        assertEquals(1, destTooFarCount)

        assertEquals(
            AcceptanceSummary(
                total = 22,
                direct = 12,
                oneTransfer = 6,
                noRoute = 2,
                originTooFar = 1,
                destinationTooFar = 1
            ),
            fixture.summary
        )
    }

    @Test
    fun allAcceptableRoutesReferenceValidRegularRoutesAndOrderedStops() {
        val walkModel = fixture.walkModel

        for (case in fixture.cases) {
            val originCandidates = candidateMap(case.origin.location, walkModel.topStops)
            val destCandidates = candidateMap(case.destination.location, walkModel.topStops)

            for (routeOption in case.acceptableRoutes) {
                assertTrue("${case.id}: acceptable route has no legs", routeOption.legs.isNotEmpty())
                for (leg in routeOption.legs) {
                    val route = routesById[leg.routeId]
                    assertNotNull("${case.id}: missing routeId=${leg.routeId}", route)
                    assertEquals("${case.id}: routeNo mismatch", route!!.routeNo, leg.routeNo)
                    assertEquals(
                        "${case.id}: route ${leg.routeId} must be REGULAR",
                        RouteGroup.REGULAR,
                        route.group
                    )

                    val direction = directionsById[leg.directionId]
                    assertNotNull("${case.id}: missing directionId=${leg.directionId}", direction)
                    assertEquals(
                        "${case.id}: direction ${leg.directionId} must belong to route ${leg.routeId}",
                        leg.routeId,
                        direction!!.routeId
                    )

                    assertNotNull("${case.id}: missing boardStationId=${leg.boardStationId}", stopsById[leg.boardStationId])
                    assertNotNull("${case.id}: missing alightStationId=${leg.alightStationId}", stopsById[leg.alightStationId])
                    assertTrue(
                        "${case.id}: boardStationId must differ from alightStationId",
                        leg.boardStationId != leg.alightStationId
                    )
                    assertTrue(
                        "${case.id}: boardStationOrder < alightStationOrder required",
                        leg.boardStationOrder < leg.alightStationOrder
                    )

                    val boardVisit = direction.visits.find {
                        it.stopId == leg.boardStationId && it.stationOrder == leg.boardStationOrder
                    }
                    val alightVisit = direction.visits.find {
                        it.stopId == leg.alightStationId && it.stationOrder == leg.alightStationOrder
                    }
                    assertNotNull(
                        "${case.id}: board (${leg.boardStationId}, order=${leg.boardStationOrder}) missing on ${leg.directionId}",
                        boardVisit
                    )
                    assertNotNull(
                        "${case.id}: alight (${leg.alightStationId}, order=${leg.alightStationOrder}) missing on ${leg.directionId}",
                        alightVisit
                    )
                }

                val firstBoard = routeOption.legs.first().boardStationId
                val lastAlight = routeOption.legs.last().alightStationId
                assertTrue(
                    "${case.id}: board stop $firstBoard not in origin top-${walkModel.topStops} within ${walkModel.maxEndWalkMeters}m",
                    firstBoard in originCandidates
                )
                assertTrue(
                    "${case.id}: alight stop $lastAlight not in destination top-${walkModel.topStops} within ${walkModel.maxEndWalkMeters}m",
                    lastAlight in destCandidates
                )
            }
        }
    }

    @Test
    fun directAndOneTransferCasesAreCompleteAndRespectTransferBounds() {
        val walkModel = fixture.walkModel

        for (case in fixture.cases) {
            val originTop = candidateMap(case.origin.location, walkModel.topStops)
            val destTop = candidateMap(case.destination.location, walkModel.topStops)
            val originAll = candidateMap(case.origin.location, Int.MAX_VALUE)
            val destAll = candidateMap(case.destination.location, Int.MAX_VALUE)

            when (case.category) {
                CaseCategory.DIRECT -> {
                    assertNull("${case.id}: DIRECT must have null transferType", case.transferType)
                    assertTrue("${case.id}: DIRECT must have acceptable routes", case.acceptableRoutes.isNotEmpty())
                    case.acceptableRoutes.forEach { option ->
                        assertEquals("${case.id}: DIRECT must have 1 leg", 1, option.legs.size)
                        assertNull("${case.id}: DIRECT must have null transferWalk", option.transferWalk)
                    }
                    val actualDirectDirs = findDirectDirections(originTop, destTop)
                    val fixtureDirectDirs = case.acceptableRoutes.map { it.legs.single().directionId }.toSet()
                    assertEquals(
                        "${case.id}: acceptableRoutes directionIds must exhaustively match brute-force direct routes",
                        actualDirectDirs,
                        fixtureDirectDirs
                    )
                }

                CaseCategory.ONE_TRANSFER -> {
                    assertTrue(
                        "${case.id}: ONE_TRANSFER must have zero direct routes across all regular stops",
                        findDirectDirections(originAll, destAll).isEmpty()
                    )
                    assertTrue("${case.id}: ONE_TRANSFER must have acceptable routes", case.acceptableRoutes.isNotEmpty())

                    // Verify purity across ALL regular stops within maxEndWalkMeters (independent of topStops).
                    val (sameAllKeys, diffAllKeys) = findOneTransferKeys(originAll, destAll)
                    val (sameTopKeys, diffTopKeys) = findOneTransferKeys(originTop, destTop)
                    val fixtureKeys = mutableSetOf<TransferKey>()

                    for (option in case.acceptableRoutes) {
                        assertEquals("${case.id}: ONE_TRANSFER must have 2 legs", 2, option.legs.size)
                        val leg1 = option.legs[0]
                        val leg2 = option.legs[1]
                        assertTrue("${case.id}: legs must use different routeIds", leg1.routeId != leg2.routeId)
                        fixtureKeys += TransferKey(
                            dir1 = leg1.directionId,
                            dir2 = leg2.directionId,
                            fromStopId = leg1.alightStationId,
                            toStopId = leg2.boardStationId
                        )

                        when (case.transferType) {
                            TransferType.SAME_STOP -> {
                                assertEquals(leg1.alightStationId, leg2.boardStationId)
                                assertNull("${case.id}: SAME_STOP transferWalk must be null", option.transferWalk)
                            }
                            TransferType.DIFFERENT_STOP -> {
                                assertTrue(leg1.alightStationId != leg2.boardStationId)
                                val walk = option.transferWalk
                                assertNotNull("${case.id}: DIFFERENT_STOP requires transferWalk", walk)
                                assertEquals(leg1.alightStationId, walk!!.fromStationId)
                                assertEquals(leg2.boardStationId, walk.toStationId)

                                val actualStraight = haversineMeters(
                                    stopsById.getValue(walk.fromStationId).location,
                                    stopsById.getValue(walk.toStationId).location
                                )
                                val actualEstimated = actualStraight * walkModel.distanceFactor
                                assertTrue(
                                    "${case.id}: transfer walk $actualEstimated m must be <= 150.0 m",
                                    actualEstimated <= 150.0
                                )
                                assertTrue(
                                    "${case.id}: straightMeters drift too large",
                                    abs(actualStraight - walk.straightMeters) <= 0.2
                                )
                                assertTrue(
                                    "${case.id}: estimatedWalkMeters drift too large",
                                    abs(actualEstimated - walk.estimatedWalkMeters) <= 0.2
                                )
                            }
                            null -> error("${case.id}: ONE_TRANSFER must specify transferType")
                        }
                    }

                    when (case.transferType) {
                        TransferType.SAME_STOP -> {
                            assertTrue("${case.id}: expected zero DIFFERENT_STOP alternatives across all stops <= 800m", diffAllKeys.isEmpty())
                            assertEquals("${case.id}: SAME_STOP alternatives mismatch (all <= 800m)", sameAllKeys, fixtureKeys)
                            assertEquals("${case.id}: SAME_STOP alternatives mismatch (topStops)", sameTopKeys, fixtureKeys)
                        }
                        TransferType.DIFFERENT_STOP -> {
                            assertTrue("${case.id}: expected zero SAME_STOP alternatives across all stops <= 800m", sameAllKeys.isEmpty())
                            assertEquals("${case.id}: DIFFERENT_STOP alternatives mismatch (all <= 800m)", diffAllKeys, fixtureKeys)
                            assertEquals("${case.id}: DIFFERENT_STOP alternatives mismatch (topStops)", diffTopKeys, fixtureKeys)
                        }
                        null -> error("${case.id}: ONE_TRANSFER must specify transferType")
                    }
                }

                CaseCategory.NO_ROUTE,
                CaseCategory.ORIGIN_TOO_FAR,
                CaseCategory.DESTINATION_TOO_FAR -> Unit
            }
        }
    }

    @Test
    fun noRouteAndBoundaryCasesMatchGeometricAndGraphTruth() {
        for (case in fixture.cases) {
            val originPool = if (case.category == CaseCategory.ORIGIN_TOO_FAR) baseline.stops else regularStops
            val destPool = if (case.category == CaseCategory.DESTINATION_TOO_FAR) baseline.stops else regularStops

            val (actualOriginStop, actualOriginDist) = nearestStop(case.origin.location, originPool)
            val (actualDestStop, actualDestDist) = nearestStop(case.destination.location, destPool)

            assertEquals("${case.id}: origin nearestStopId mismatch", actualOriginStop.id, case.origin.nearestStopId)
            assertTrue(
                "${case.id}: origin nearestStopDistanceMeters mismatch",
                abs(actualOriginDist - case.origin.nearestStopDistanceMeters) <= 0.5
            )
            assertEquals("${case.id}: destination nearestStopId mismatch", actualDestStop.id, case.destination.nearestStopId)
            assertTrue(
                "${case.id}: destination nearestStopDistanceMeters mismatch",
                abs(actualDestDist - case.destination.nearestStopDistanceMeters) <= 0.5
            )

            when (case.category) {
                CaseCategory.NO_ROUTE -> {
                    assertTrue("${case.id}: NO_ROUTE must have empty acceptableRoutes", case.acceptableRoutes.isEmpty())
                    assertTrue("${case.id}: origin must be <= 500m from regular stop", actualOriginDist <= 500.0)
                    assertTrue("${case.id}: destination must be <= 500m from regular stop", actualDestDist <= 500.0)
                    val originAll = candidateMap(case.origin.location, Int.MAX_VALUE)
                    val destAll = candidateMap(case.destination.location, Int.MAX_VALUE)
                    assertTrue(
                        "${case.id}: NO_ROUTE unexpectedly has direct route",
                        findDirectDirections(originAll, destAll).isEmpty()
                    )
                    val (sameStop, diffStop) = findOneTransferKeys(originAll, destAll)
                    assertTrue("${case.id}: NO_ROUTE unexpectedly has SAME_STOP transfer", sameStop.isEmpty())
                    assertTrue("${case.id}: NO_ROUTE unexpectedly has DIFFERENT_STOP transfer", diffStop.isEmpty())
                }

                CaseCategory.ORIGIN_TOO_FAR -> {
                    assertTrue("${case.id}: ORIGIN_TOO_FAR must have empty acceptableRoutes", case.acceptableRoutes.isEmpty())
                    assertTrue("${case.id}: origin must be > 2000m from ALL stops", actualOriginDist > 2000.0)
                    assertTrue("${case.id}: destination must be <= 500m from regular stop", actualDestDist <= 500.0)
                }

                CaseCategory.DESTINATION_TOO_FAR -> {
                    assertTrue("${case.id}: DESTINATION_TOO_FAR must have empty acceptableRoutes", case.acceptableRoutes.isEmpty())
                    assertTrue("${case.id}: origin must be <= 500m from regular stop", actualOriginDist <= 500.0)
                    assertTrue("${case.id}: destination must be > 2000m from ALL stops", actualDestDist > 2000.0)
                }

                CaseCategory.DIRECT,
                CaseCategory.ONE_TRANSFER -> Unit
            }
        }
    }

    @Test
    fun acceptanceCasesMarkdownMatchesJsonFixturePerRow() {
        val mdFile = File("../docs/qa/acceptance-cases.md")
        assertTrue("Missing docs/qa/acceptance-cases.md at ${mdFile.path}", mdFile.isFile)
        val markdown = mdFile.readText(Charsets.UTF_8)
        val detailRowPattern = Regex("""^\|\s*`((?:ACC|BND)-\d+)`\s*\|""")
        val rowsById = markdown.lines()
            .mapNotNull { line ->
                val match = detailRowPattern.find(line) ?: return@mapNotNull null
                match.groupValues[1] to line
            }
            .toMap()

        assertEquals("Markdown detail table row count mismatch", fixture.cases.size, rowsById.size)

        for (case in fixture.cases) {
            val row = rowsById[case.id]
            assertNotNull("Markdown missing row for ${case.id}", row)
            val cells = row!!.trim().removeSurrounding("|").split("|").map { it.trim() }
            assertEquals("${case.id}: expected 6 table columns", 6, cells.size)

            val originCell = cells[1]
            val destCell = cells[2]
            val categoryCell = cells[3]
            val routesCell = cells[4]

            val oCoords = String.format(Locale.US, "(%.6f, %.6f)", case.origin.lat, case.origin.lng)
            val dCoords = String.format(Locale.US, "(%.6f, %.6f)", case.destination.lat, case.destination.lng)
            assertTrue("${case.id}: origin name mismatch", originCell.contains(case.origin.name))
            assertTrue("${case.id}: origin coords mismatch", originCell.contains(oCoords))
            assertTrue("${case.id}: origin nearestStopId mismatch", originCell.contains("Trạm `${case.origin.nearestStopId}`"))
            assertTrue("${case.id}: origin distance mismatch", originCell.contains("`${case.origin.nearestStopDistanceMeters}` m"))

            assertTrue("${case.id}: dest name mismatch", destCell.contains(case.destination.name))
            assertTrue("${case.id}: dest coords mismatch", destCell.contains(dCoords))
            assertTrue("${case.id}: dest nearestStopId mismatch", destCell.contains("Trạm `${case.destination.nearestStopId}`"))
            assertTrue("${case.id}: dest distance mismatch", destCell.contains("`${case.destination.nearestStopDistanceMeters}` m"))

            assertTrue("${case.id}: category mismatch", categoryCell.contains("`${case.category.name}`"))
            case.transferType?.let { xfer ->
                assertTrue("${case.id}: transferType mismatch", categoryCell.contains("`${xfer.name}`"))
            }

            if (case.acceptableRoutes.isEmpty()) {
                assertTrue("${case.id}: empty routes text missing", routesCell.contains("Không có Phương án hợp lệ"))
            } else {
                for (option in case.acceptableRoutes) {
                    for (leg in option.legs) {
                        val expectedLeg =
                            "Tuyến `${leg.routeNo}` (`routeId=${leg.routeId}`, `${leg.directionId}`): " +
                                "Trạm `${leg.boardStationId}` (`StationOrder ${leg.boardStationOrder}`) → " +
                                "Trạm `${leg.alightStationId}` (`StationOrder ${leg.alightStationOrder}`)"
                        assertTrue("${case.id}: row missing exact leg $expectedLeg", routesCell.contains(expectedLeg))
                    }
                    option.transferWalk?.let { tw ->
                        val expectedWalk =
                            "đi bộ chuyển `${tw.fromStationId} → ${tw.toStationId}` " +
                                "(`${tw.straightMeters}` m chim bay / `${tw.estimatedWalkMeters}` m đi bộ)"
                        assertTrue("${case.id}: row missing transferWalk $expectedWalk", routesCell.contains(expectedWalk))
                    }
                }
            }
        }

        assertFalse(
            "Markdown must not use avoided term 'Chiều đi' / 'Chiều về'",
            Regex("""\bchiều\s+(đi|về)\b""", RegexOption.IGNORE_CASE).containsMatchIn(markdown)
        )
    }

    private fun candidateMap(point: LatLng, topN: Int): Map<Int, Double> {
        val walkModel = fixture.walkModel
        return regularStops
            .map { stop -> stop to haversineMeters(point, stop.location) }
            .filter { (_, dist) -> dist <= walkModel.candidateRadiusMeters + EPSILON }
            .sortedWith(compareBy({ it.second }, { it.first.id }))
            .take(topN)
            .filter { (_, dist) -> dist * walkModel.distanceFactor <= walkModel.maxEndWalkMeters + EPSILON }
            .associate { (stop, dist) -> stop.id to dist }
    }

    private fun nearestStop(point: LatLng, pool: List<Stop>): Pair<Stop, Double> =
        pool.map { stop -> stop to haversineMeters(point, stop.location) }
            .minWith(compareBy({ it.second }, { it.first.id }))

    private fun hasDistinctOrderedPair(
        visits: List<StopVisit>,
        boardRange: IntRange,
        alightRange: IntRange,
        predicate: (boardStopId: Int, alightStopId: Int) -> Boolean
    ): Boolean {
        for (boardIdx in boardRange) {
            val boardStop = visits[boardIdx].stopId
            for (alightIdx in alightRange) {
                if (alightIdx > boardIdx) {
                    val alightStop = visits[alightIdx].stopId
                    if (alightStop != boardStop && predicate(boardStop, alightStop)) {
                        return true
                    }
                }
            }
        }
        return false
    }

    private fun findDirectDirections(originStops: Map<Int, Double>, destStops: Map<Int, Double>): Set<String> {
        val result = mutableSetOf<String>()
        for (direction in regularDirections) {
            val visits = direction.visits
            val matched = hasDistinctOrderedPair(visits, visits.indices, visits.indices) { board, alight ->
                board in originStops && alight in destStops
            }
            if (matched) result += direction.id
        }
        return result
    }

    private fun findOneTransferKeys(
        originStops: Map<Int, Double>,
        destStops: Map<Int, Double>
    ): Pair<Set<TransferKey>, Set<TransferKey>> {
        val leg2ByBoard = HashMap<Int, MutableList<RouteDirection>>()
        for (direction in regularDirections) {
            val visits = direction.visits
            var maxDestIdx = -1
            for (i in visits.lastIndex downTo 1) {
                if (visits[i].stopId in destStops) {
                    maxDestIdx = i
                    break
                }
            }
            if (maxDestIdx <= 0) continue
            for (boardIdx in 0 until maxDestIdx) {
                val canReachDest = hasDistinctOrderedPair(visits, boardIdx..boardIdx, boardIdx + 1..maxDestIdx) { _, alight ->
                    alight in destStops
                }
                if (canReachDest) {
                    leg2ByBoard.getOrPut(visits[boardIdx].stopId) { mutableListOf() } += direction
                }
            }
        }

        val sameStop = mutableSetOf<TransferKey>()
        val diffStop = mutableSetOf<TransferKey>()
        for (direction in regularDirections) {
            val visits = direction.visits
            val minOriginIdx = visits.indexOfFirst { it.stopId in originStops }
            if (minOriginIdx < 0) continue
            for (alightIdx in minOriginIdx + 1 until visits.size) {
                val mid1 = visits[alightIdx].stopId
                val hasOrigin = hasDistinctOrderedPair(visits, minOriginIdx until alightIdx, alightIdx..alightIdx) { board, _ ->
                    board in originStops
                }
                if (!hasOrigin) continue

                leg2ByBoard[mid1]?.forEach { dir2 ->
                    if (dir2.routeId != direction.routeId) {
                        sameStop += TransferKey(direction.id, dir2.id, mid1, mid1)
                    }
                }
                transferNeighborsWithinMaxWalk[mid1]?.forEach { mid2 ->
                    leg2ByBoard[mid2]?.forEach { dir2 ->
                        if (dir2.routeId != direction.routeId) {
                            diffStop += TransferKey(direction.id, dir2.id, mid1, mid2)
                        }
                    }
                }
            }
        }
        return sameStop to diffStop
    }

    private data class TransferKey(
        val dir1: String,
        val dir2: String,
        val fromStopId: Int,
        val toStopId: Int
    )

    companion object {
        private const val EPSILON = 1e-6

        private lateinit var baseline: BaselineData
        private lateinit var fixture: AcceptanceFixture
        private lateinit var stopsById: Map<Int, Stop>
        private lateinit var routesById: Map<Int, Route>
        private lateinit var directionsById: Map<String, RouteDirection>
        private lateinit var regularDirections: List<RouteDirection>
        private lateinit var regularStops: List<Stop>
        private lateinit var transferNeighborsWithinMaxWalk: Map<Int, List<Int>>

        @JvmStatic
        @BeforeClass
        fun setUp() {
            val repo = AssetDataRepository { name ->
                File("src/main/assets/baseline", name).readBytes()
            }
            baseline = runBlocking { repo.loadBaseline() }
            val jsonStream = AcceptanceCasesFixtureTest::class.java.classLoader
                ?.getResourceAsStream("acceptance/cases.json")
                ?: error("Missing test resource acceptance/cases.json on classpath")
            val rawJson = jsonStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            fixture = Json.decodeFromString(AcceptanceFixture.serializer(), rawJson)

            stopsById = baseline.stops.associateBy { it.id }
            routesById = baseline.routes.associateBy { it.id }
            directionsById = baseline.directions.associateBy { it.id }
            val regularRouteIds = baseline.routes
                .asSequence()
                .filter { it.group == RouteGroup.REGULAR }
                .map { it.id }
                .toSet()
            regularDirections = baseline.directions.filter { it.routeId in regularRouteIds }
            val regularStopIds = regularDirections
                .flatMapTo(mutableSetOf()) { dir -> dir.visits.map { it.stopId } }
            regularStops = regularStopIds.mapNotNull { stopsById[it] }

            val maxWalk = fixture.walkModel.maxTransferWalkMeters.toDouble()
            val factor = fixture.walkModel.distanceFactor
            transferNeighborsWithinMaxWalk = regularStops.associate { stop ->
                val neighbors = regularStops.asSequence()
                    .filter { other -> other.id != stop.id }
                    .filter { other -> haversineMeters(stop.location, other.location) * factor <= maxWalk + EPSILON }
                    .map { it.id }
                    .toList()
                stop.id to neighbors
            }
        }
    }
}

@Serializable
private enum class CaseCategory {
    DIRECT,
    ONE_TRANSFER,
    NO_ROUTE,
    ORIGIN_TOO_FAR,
    DESTINATION_TOO_FAR
}

@Serializable
private enum class TransferType {
    SAME_STOP,
    DIFFERENT_STOP
}

@Serializable
private data class AcceptanceFixture(
    val schemaVersion: Int,
    val datasetVersion: String,
    val walkModel: AcceptanceWalkModel,
    val summary: AcceptanceSummary,
    val cases: List<AcceptanceCase>
)

@Serializable
private data class AcceptanceWalkModel(
    val type: String,
    val distanceFactor: Double,
    val candidateRadiusMeters: Int,
    val topStops: Int,
    val maxEndWalkMeters: Int,
    val maxTransferWalkMeters: Int
)

@Serializable
private data class AcceptanceSummary(
    val total: Int,
    val direct: Int,
    val oneTransfer: Int,
    val noRoute: Int,
    val originTooFar: Int,
    val destinationTooFar: Int
)

@Serializable
private data class AcceptanceCase(
    val id: String,
    val name: String,
    val category: CaseCategory,
    val transferType: TransferType? = null,
    val origin: AcceptancePoint,
    val destination: AcceptancePoint,
    val acceptableRoutes: List<AcceptableRoute>,
    val notes: String
)

@Serializable
private data class AcceptancePoint(
    val name: String,
    val lat: Double,
    val lng: Double,
    val nearestStopId: Int,
    val nearestStopDistanceMeters: Double
) {
    val location: LatLng get() = LatLng(lat, lng)
}

@Serializable
private data class AcceptableRoute(
    val legs: List<AcceptableLeg>,
    val transferWalk: TransferWalkInfo? = null
)

@Serializable
private data class AcceptableLeg(
    val routeId: Int,
    val routeNo: String,
    val directionId: String,
    val boardStationId: Int,
    val boardStationOrder: Int,
    val alightStationId: Int,
    val alightStationOrder: Int
)

@Serializable
private data class TransferWalkInfo(
    val fromStationId: Int,
    val toStationId: Int,
    val straightMeters: Double,
    val estimatedWalkMeters: Double
)
