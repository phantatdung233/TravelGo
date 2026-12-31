package com.travelgo.app.core.domain

import com.travelgo.app.acceptance.readTestBaselineResource
import com.travelgo.app.core.baseline.AssetDataRepository
import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.DatasetCounts
import com.travelgo.app.core.model.DatasetManifest
import com.travelgo.app.core.model.Headway
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.OperatingHours
import com.travelgo.app.core.model.Route
import com.travelgo.app.core.model.RouteDirection
import com.travelgo.app.core.model.SIMULATED_ARRIVING_SOON_THRESHOLD_SECONDS
import com.travelgo.app.core.model.ShapeSegment
import com.travelgo.app.core.model.Stop
import com.travelgo.app.core.model.StopVisit
import com.travelgo.app.core.model.averageMinutes
import com.travelgo.app.core.model.formatSimulatedEtaCompact
import com.travelgo.app.core.model.formatSimulatedEtaDetailed
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class SimulatedBusTrackerTest {

    private fun testStop(id: Int, lat: Double, lng: Double) =
        Stop(id, "Trạm $id", "Địa chỉ $id", LatLng(lat, lng), "tram $id")

    private fun testRoute(
        id: Int,
        headway: Headway = Headway(10, 15),
        timeOfTrip: String = "40",
        operatingHours: OperatingHours = OperatingHours(300, 1200),
        directionIds: List<String> = listOf("R$id:0", "R$id:1")
    ) = Route(
        id = id,
        routeNo = id.toString().padStart(2, '0'),
        name = "Tuyến $id",
        type = "Phổ thông - Có trợ giá",
        operator = "Test",
        fareVnd = 5000,
        headway = headway,
        operatingHours = operatingHours,
        timeOfTrip = timeOfTrip,
        totalTrip = "100",
        timetableIn = "",
        timetableOut = "",
        directionIds = directionIds
    )

    private fun straightSegment(from: Stop, to: Stop): ShapeSegment {
        val path = listOf(from.location, to.location)
        return ShapeSegment(path, haversineMeters(from.location, to.location))
    }

    private fun baselineOf(
        routes: List<Route>,
        directions: List<RouteDirection>,
        stops: List<Stop>
    ) = BaselineData(
        manifest = DatasetManifest(
            version = "1.0.0",
            releasedAt = "2026-12-01",
            sizeBytes = 0L,
            files = emptyMap(),
            counts = DatasetCounts(
                routes = routes.size,
                directions = directions.size,
                stops = stops.size,
                stopVisits = directions.sumOf { it.visits.size }
            )
        ),
        stops = stops,
        directions = directions,
        routes = routes
    )

    @Test
    fun etaFormattersRenderArrivingUnder60SecondsAndMonotonicMinutesAtOrAbove60() {
        assertEquals("Đang tới", formatSimulatedEtaCompact(-5))
        assertEquals("Đang tới", formatSimulatedEtaCompact(0))
        assertEquals("Đang tới", formatSimulatedEtaCompact(1))
        assertEquals("Đang tới", formatSimulatedEtaCompact(59))
        assertEquals("~1 phút", formatSimulatedEtaCompact(60))
        assertEquals("~1 phút", formatSimulatedEtaCompact(119))
        assertEquals("~2 phút", formatSimulatedEtaCompact(120))
        assertEquals("~5 phút", formatSimulatedEtaCompact(300))

        assertEquals("Xe đang tới", formatSimulatedEtaDetailed(-5))
        assertEquals("Xe đang tới", formatSimulatedEtaDetailed(0))
        assertEquals("Xe đang tới", formatSimulatedEtaDetailed(59))
        assertEquals("Xe tới ~1 phút", formatSimulatedEtaDetailed(60))
        assertEquals("Xe tới ~1 phút", formatSimulatedEtaDetailed(119))
        assertEquals("Xe tới ~2 phút", formatSimulatedEtaDetailed(120))
        assertEquals("Xe tới ~5 phút", formatSimulatedEtaDetailed(300))
    }

    @Test
    fun busesForRouteIsDeterministic24x7ClampsFleetSizeAndFiltersDirections() {
        val stopA = testStop(1, 10.770, 106.690)
        val stopB = testStop(2, 10.770, 106.710)
        // Route 1: timeOfTrip=40, headway avg=10 -> 4 buses per direction
        val routeNormal = testRoute(id = 1, headway = Headway(10, 10), timeOfTrip = "40")
        // Route 2: timeOfTrip=20, headway avg=60 -> ratio 0.33 -> clamped to 2 buses
        val routeSparse = testRoute(id = 2, headway = Headway(60, 60), timeOfTrip = "20", directionIds = listOf("R2:0"))
        // Route 3: timeOfTrip=120, headway avg=5 -> ratio 24 -> clamped to 6 buses
        val routeDense = testRoute(id = 3, headway = Headway(5, 5), timeOfTrip = "120", directionIds = listOf("R3:0"))

        val dir1Out = RouteDirection(
            id = "R1:0",
            routeId = 1,
            direction = 0,
            name = "A → B",
            visits = listOf(
                StopVisit(1, 1, ShapeSegment(emptyList(), 0.0)),
                StopVisit(2, 2, straightSegment(stopA, stopB))
            )
        )
        val dir1Ret = RouteDirection(
            id = "R1:1",
            routeId = 1,
            direction = 1,
            name = "B → A",
            visits = listOf(
                StopVisit(2, 1, ShapeSegment(emptyList(), 0.0)),
                StopVisit(1, 2, straightSegment(stopB, stopA))
            )
        )
        val dir2Out = dir1Out.copy(id = "R2:0", routeId = 2)
        val dir3Out = dir1Out.copy(id = "R3:0", routeId = 3)

        val data = baselineOf(
            routes = listOf(routeNormal, routeSparse, routeDense),
            directions = listOf(dir1Out, dir1Ret, dir2Out, dir3Out),
            stops = listOf(stopA, stopB)
        )
        val trackerA = SimulatedBusTracker.from(data)
        val trackerB = SimulatedBusTracker.from(data)

        // 02:00 AM ICT (outside 05:00 - 20:00 operatingHours) — must still run 24/7
        val twoAmIct = Instant.parse("2026-06-15T19:00:00Z").toEpochMilli()

        val outboundFirst = trackerA.busesForRoute(routeId = 1, directionIndex = 0, nowMillis = twoAmIct)
        val outboundSecond = trackerB.busesForRoute(routeId = 1, directionIndex = 0, nowMillis = twoAmIct)
        assertEquals(outboundFirst, outboundSecond)
        assertEquals(4, outboundFirst.size)
        assertTrue(outboundFirst.all { it.routeId == 1 && it.directionIndex == 0 })
        assertEquals(4, outboundFirst.map { it.id }.toSet().size)

        val inbound = trackerA.busesForRoute(routeId = 1, directionIndex = 1, nowMillis = twoAmIct)
        assertEquals(4, inbound.size)
        assertTrue(inbound.all { it.routeId == 1 && it.directionIndex == 1 })

        val both = trackerA.busesForRoute(routeId = 1, directionIndex = null, nowMillis = twoAmIct)
        assertEquals(8, both.size)
        assertEquals(outboundFirst + inbound, both)

        // Fleet clamping to 2..6
        assertEquals(2, trackerA.busesForRoute(routeId = 2, directionIndex = 0, nowMillis = twoAmIct).size)
        assertEquals(6, trackerA.busesForRoute(routeId = 3, directionIndex = 0, nowMillis = twoAmIct).size)

        // Unknown route or direction returns empty list
        assertEquals(emptyList<SimulatedBusPosition>(), trackerA.busesForRoute(routeId = 999, directionIndex = null, nowMillis = twoAmIct))
        assertEquals(emptyList<SimulatedBusPosition>(), trackerA.busesForRoute(routeId = 1, directionIndex = 2, nowMillis = twoAmIct))

        // Different directions of the same route have distinct phase offsets (positions don't mirror at same t)
        val outboundNormalizedProgress = outboundFirst.map {
            (it.position.longitude - stopA.location.longitude) / (stopB.location.longitude - stopA.location.longitude)
        }
        val inboundNormalizedProgress = inbound.map {
            (stopB.location.longitude - it.position.longitude) / (stopB.location.longitude - stopA.location.longitude)
        }
        assertNotEquals(outboundNormalizedProgress, inboundNormalizedProgress)
    }

    private fun angularDiffDegrees(a: Float, b: Float): Float {
        val raw = ((a - b) % 360f + 540f) % 360f - 180f
        return kotlin.math.abs(raw)
    }

    @Test
    fun cardinalBearingsStopDwell14SecondsAndTerminalIncomingBearing() {
        val s1 = testStop(1, 10.770, 106.700)
        val s2 = testStop(2, 10.780, 106.700) // North of s1
        val s3 = testStop(3, 10.780, 106.710) // East of s2
        val s4 = testStop(4, 10.770, 106.710) // South of s3
        val s5 = testStop(5, 10.770, 106.700) // West of s4 (back near s1)

        val route = testRoute(id = 10, headway = Headway(30, 30), timeOfTrip = "10", directionIds = listOf("R10:0"))
        val dir = RouteDirection(
            id = "R10:0",
            routeId = 10,
            direction = 0,
            name = "Box Loop",
            visits = listOf(
                StopVisit(1, 1, ShapeSegment(emptyList(), 0.0)),
                StopVisit(2, 2, straightSegment(s1, s2)),
                StopVisit(3, 3, straightSegment(s2, s3)),
                StopVisit(4, 4, straightSegment(s3, s4)),
                StopVisit(5, 5, straightSegment(s4, s5))
            )
        )
        val tracker = SimulatedBusTracker.from(baselineOf(listOf(route), listOf(dir), listOf(s1, s2, s3, s4, s5)))

        // Sample bus 0 across the full 10-minute (600s) cycle at 1-second resolution
        val samples = (0 until 600).map { sec ->
            tracker.busesForRoute(routeId = 10, directionIndex = 0, nowMillis = sec * 1_000L)
                .single { it.busIndex == 0 }
        }

        // Verify 14-second dwell count at every stop (1..5)
        for (stopId in 1..5) {
            val dwellSamples = samples.filter { it.isDwelling && it.dwellingStopId == stopId }
            assertEquals("Stop $stopId should dwell for 14 seconds", 14, dwellSamples.size)
        }

        // Dwelling bearings: outgoing bearing at stops 1..4, incoming bearing at terminal stop 5
        val expectedDwellBearings = mapOf(
            1 to 0f,    // outgoing North
            2 to 90f,   // outgoing East
            3 to 180f,  // outgoing South
            4 to 270f,  // outgoing West
            5 to 270f   // terminal preserves incoming West
        )
        for ((stopId, expectedDeg) in expectedDwellBearings) {
            val dwellSamples = samples.filter { it.isDwelling && it.dwellingStopId == stopId }
            assertTrue(
                "Stop $stopId dwell bearings should match $expectedDeg°, got ${dwellSamples.map { it.bearingDegrees }.distinct()}",
                dwellSamples.all { angularDiffDegrees(it.bearingDegrees, expectedDeg) < 2f }
            )
        }

        // Moving samples must cover all 4 cardinal directions
        val moving = samples.filterNot { it.isDwelling }
        for (cardinal in listOf(0f, 90f, 180f, 270f)) {
            assertTrue(
                "Expected moving samples heading $cardinal°",
                moving.any { angularDiffDegrees(it.bearingDegrees, cardinal) < 2f }
            )
        }
    }

    @Test
    fun nextEtaForStopAndNextEtasForStopStaySynchronizedWithVehiclePositionsAndForRouteFactory() {
        val s1 = testStop(1, 10.770, 106.700)
        val s2 = testStop(2, 10.780, 106.700)
        val s3 = testStop(3, 10.790, 106.700)
        val sOther = testStop(4, 10.800, 106.720)

        // Route 1: timeOfTrip=20m (1200s), headway=10m -> 2 buses spaced 600s apart, visits s1->s2->s3 (dir 0) and s3->s2->s1 (dir 1)
        val route1 = testRoute(id = 1, headway = Headway(10, 10), timeOfTrip = "20")
        val r1Out = RouteDirection(
            id = "R1:0",
            routeId = 1,
            direction = 0,
            name = "1 → 3",
            visits = listOf(
                StopVisit(1, 1, ShapeSegment(emptyList(), 0.0)),
                StopVisit(2, 2, straightSegment(s1, s2)),
                StopVisit(3, 3, straightSegment(s2, s3))
            )
        )
        val r1Ret = RouteDirection(
            id = "R1:1",
            routeId = 1,
            direction = 1,
            name = "3 → 1",
            visits = listOf(
                StopVisit(3, 1, ShapeSegment(emptyList(), 0.0)),
                StopVisit(2, 2, straightSegment(s3, s2)),
                StopVisit(1, 3, straightSegment(s2, s1))
            )
        )
        // Route 2 only serves s2 -> sOther (does NOT serve s1)
        val route2 = testRoute(id = 2, headway = Headway(15, 15), timeOfTrip = "30", directionIds = listOf("R2:0"))
        val r2Out = RouteDirection(
            id = "R2:0",
            routeId = 2,
            direction = 0,
            name = "2 → 4",
            visits = listOf(
                StopVisit(2, 1, ShapeSegment(emptyList(), 0.0)),
                StopVisit(4, 2, straightSegment(s2, sOther))
            )
        )

        val stops = listOf(s1, s2, s3, sOther)
        val data = baselineOf(listOf(route1, route2), listOf(r1Out, r1Ret, r2Out), stops)
        val fullTracker = SimulatedBusTracker.from(data)
        val singleDirOutTracker = SimulatedBusTracker.forRoute(route1, listOf(r1Out), stops.associateBy { it.id })
        val singleDirRetTracker = SimulatedBusTracker.forRoute(route1, listOf(r1Ret), stops.associateBy { it.id })
        val route1Tracker = SimulatedBusTracker.forRoute(route1, listOf(r1Out, r1Ret), stops.associateBy { it.id })

        // Verify forRoute matches from identically
        val probeTime = 1_750_000_000_000L
        assertEquals(
            fullTracker.busesForRoute(1, null, probeTime),
            route1Tracker.busesForRoute(1, null, probeTime)
        )
        assertEquals(
            fullTracker.nextEtaForStop(2, 1, probeTime),
            route1Tracker.nextEtaForStop(2, 1, probeTime)
        )

        // Find exact first second when bus 0 of dir 0 starts dwelling at stop 2
        val base = 1_750_000_000_000L
        val arrivalSec = (0 until 1200).first { sec ->
            val prev = singleDirOutTracker.busesForRoute(1, 0, base + (sec - 1) * 1_000L).single { it.busIndex == 0 }
            val curr = singleDirOutTracker.busesForRoute(1, 0, base + sec * 1_000L).single { it.busIndex == 0 }
            !prev.isDwelling && curr.isDwelling && curr.dwellingStopId == 2
        }
        val arrivalMillis = base + arrivalSec * 1_000L

        // During the full 14 seconds of dwell at stop 2, ETA must be 0s ("Đang tới" / "Xe đang tới")
        for (offsetSec in 0 until 14) {
            val eta = singleDirOutTracker.nextEtaForStop(2, 1, arrivalMillis + offsetSec * 1_000L)!!
            assertEquals("Expected 0s ETA at dwell offset ${offsetSec}s", 0, eta.secondsUntilArrival)
            assertTrue(eta.isDwellingAtStop)
            assertEquals("Đang tới", formatSimulatedEtaCompact(eta.secondsUntilArrival))
            assertEquals("Xe đang tới", formatSimulatedEtaDetailed(eta.secondsUntilArrival))
        }

        // Countdown from 130s before arrival to arrival: strictly monotonic decrease, exact formatting thresholds
        var previousSeconds = Int.MAX_VALUE
        for (leadSec in 130 downTo 0) {
            val t = arrivalMillis - leadSec * 1_000L
            val eta = singleDirOutTracker.nextEtaForStop(2, 1, t)!!
            assertTrue("ETA must decrease monotonically: prev=$previousSeconds curr=${eta.secondsUntilArrival}", eta.secondsUntilArrival <= previousSeconds)
            previousSeconds = eta.secondsUntilArrival
            if (leadSec in 60..119) {
                assertEquals("~1 phút", formatSimulatedEtaCompact(eta.secondsUntilArrival))
                assertEquals("Xe tới ~1 phút", formatSimulatedEtaDetailed(eta.secondsUntilArrival))
            } else if (leadSec in 1..59) {
                assertEquals("Đang tới", formatSimulatedEtaCompact(eta.secondsUntilArrival))
                assertEquals("Xe đang tới", formatSimulatedEtaDetailed(eta.secondsUntilArrival))
            }
        }
        assertEquals(0, previousSeconds)

        // Multi-direction stop (stop 2 served by dir 0 and dir 1): picks minimum across both directions
        val outEta = singleDirOutTracker.nextEtaForStop(2, 1, probeTime)!!
        val retEta = singleDirRetTracker.nextEtaForStop(2, 1, probeTime)!!
        val combinedEta = fullTracker.nextEtaForStop(2, 1, probeTime)!!
        assertEquals(minOf(outEta.secondsUntilArrival, retEta.secondsUntilArrival), combinedEta.secondsUntilArrival)

        // nextEtasForStop returns all routes serving stop 2 (routes 1 & 2) and only route 1 at stop 1
        val etasAtStop2 = fullTracker.nextEtasForStop(2, probeTime)
        assertEquals(setOf(1, 2), etasAtStop2.keys)
        assertEquals(combinedEta, etasAtStop2[1])
        assertEquals(fullTracker.nextEtaForStop(2, 2, probeTime), etasAtStop2[2])

        val etasAtStop1 = fullTracker.nextEtasForStop(1, probeTime)
        assertEquals(setOf(1), etasAtStop1.keys)
        assertEquals(null, fullTracker.nextEtaForStop(1, 2, probeTime))
        assertEquals(null, fullTracker.nextEtaForStop(999, 1, probeTime))
        assertEquals(emptyMap<Int, SimulatedStopEta>(), fullTracker.nextEtasForStop(999, probeTime))
    }

    @Test
    fun followsBentRoadPolylineFallsBackToStraightLineAndScalesDwellOnShortTrips() {
        val stopA = testStop(1, 10.770, 106.700)
        val corner = LatLng(10.780, 106.700) // ~1.11 km North of A
        val stopB = testStop(2, 10.780, 106.710) // ~1.09 km East of corner
        val diagonalMidpoint = LatLng(10.775, 106.705)

        val lPath = listOf(stopA.location, corner, stopB.location)
        val lLength = haversineMeters(stopA.location, corner) + haversineMeters(corner, stopB.location)
        val routeBent = testRoute(id = 20, headway = Headway(30, 30), timeOfTrip = "10", directionIds = listOf("R20:0"))
        val dirBent = RouteDirection(
            id = "R20:0",
            routeId = 20,
            direction = 0,
            name = "A → corner → B",
            visits = listOf(
                StopVisit(1, 1, ShapeSegment(emptyList(), 0.0)),
                StopVisit(2, 2, ShapeSegment(lPath, lLength))
            )
        )
        val bentTracker = SimulatedBusTracker.forRoute(routeBent, listOf(dirBent), mapOf(1 to stopA, 2 to stopB))
        val bentSamples = (0 until 600).map { sec ->
            bentTracker.busesForRoute(20, 0, sec * 1_000L).single { it.busIndex == 0 }
        }
        val movingBent = bentSamples.filterNot { it.isDwelling }
        val minDistToCorner = movingBent.minOf { haversineMeters(it.position, corner) }
        val minDistToDiagonalMid = movingBent.minOf { haversineMeters(it.position, diagonalMidpoint) }
        assertTrue("Bus should pass right over road corner vertex (minDist=${minDistToCorner}m)", minDistToCorner < 15.0)
        assertTrue("Bus must NOT cut diagonally across buildings (minDistToDiagonal=${minDistToDiagonalMid}m)", minDistToDiagonalMid > 400.0)

        // Straight-line fallback when segment.path has < 2 points
        val dirMissingShape = dirBent.copy(
            id = "R21:0",
            routeId = 21,
            visits = listOf(
                StopVisit(1, 1, ShapeSegment(emptyList(), 0.0)),
                StopVisit(2, 2, ShapeSegment(emptyList(), 0.0))
            )
        )
        val routeMissingShape = testRoute(id = 21, headway = Headway(10, 10), timeOfTrip = "10", directionIds = listOf("R21:0"))
        val fallbackTracker = SimulatedBusTracker.forRoute(routeMissingShape, listOf(dirMissingShape), mapOf(1 to stopA, 2 to stopB))
        val fallbackSamples = (0 until 600).map { sec ->
            fallbackTracker.busesForRoute(21, 0, sec * 1_000L).single { it.busIndex == 0 }
        }
        val minDistOnStraightFallback = fallbackSamples.minOf { haversineMeters(it.position, diagonalMidpoint) }
        assertTrue(
            "Straight-line fallback should travel through midpoint between stops (minDist=${minDistOnStraightFallback}m)",
            minDistOnStraightFallback < 20.0
        )

        // Pathologically short trip (10 stops in 1 minute): dwell scales proportionally and travel stays strictly positive
        val shortStops = (1..10).map { i -> testStop(i, 10.770 + i * 0.001, 106.700) }
        val shortVisits = shortStops.mapIndexed { idx, stop ->
            if (idx == 0) StopVisit(stop.id, 1, ShapeSegment(emptyList(), 0.0))
            else StopVisit(stop.id, idx + 1, straightSegment(shortStops[idx - 1], stop))
        }
        val routeShort = testRoute(id = 22, headway = Headway(10, 10), timeOfTrip = "1", directionIds = listOf("R22:0"))
        val dirShort = RouteDirection("R22:0", 22, 0, "Short", shortVisits)
        val shortTracker = SimulatedBusTracker.forRoute(routeShort, listOf(dirShort), shortStops.associateBy { it.id })
        val shortSamples = (0 until 60).map { sec ->
            shortTracker.busesForRoute(22, 0, sec * 1_000L).single { it.busIndex == 0 }
        }
        assertTrue("Short trip must still have strictly positive moving ticks", shortSamples.any { !it.isDwelling })
        assertTrue("Short trip must still dwell at stops", shortSamples.any { it.isDwelling })
    }

    @Test
    fun parsesTripRangesAndFallsBackFromPathLengthWhenTimeOfTripInvalid() {
        val stopA = testStop(1, 10.770, 106.700)
        // ~12 km away (~12_000m / 300 m/min = 40 min fallback)
        val stopFar = testStop(2, 10.878, 106.700)
        val dirBase = RouteDirection(
            id = "R30:0",
            routeId = 30,
            direction = 0,
            name = "A → Far",
            visits = listOf(
                StopVisit(1, 1, ShapeSegment(emptyList(), 0.0)),
                StopVisit(2, 2, straightSegment(stopA, stopFar))
            )
        )
        val stopsMap = mapOf(1 to stopA, 2 to stopFar)

        // Range "50 - 60" -> average 55 min, headway 10..12 (avg 11) -> 55/11 = 5 buses
        val rangeRoute = testRoute(id = 30, headway = Headway(10, 12), timeOfTrip = "50 - 60", directionIds = listOf("R30:0"))
        val rangeTracker = SimulatedBusTracker.forRoute(rangeRoute, listOf(dirBase), stopsMap)
        assertEquals(5, rangeTracker.busesForRoute(30, 0, 1_750_000_000_000L).size)

        // Negative or blank timeOfTrip falls back to path length (~12km / 300m/min = ~40 min -> 40/10 = 4 buses, NOT 10/10=2)
        for (invalidTrip in listOf("", "N/A", "0", "-10")) {
            val routeInvalid = testRoute(id = 31, headway = Headway(10, 10), timeOfTrip = invalidTrip, directionIds = listOf("R31:0"))
            val dirInvalid = dirBase.copy(id = "R31:0", routeId = 31)
            val invalidTracker = SimulatedBusTracker.forRoute(routeInvalid, listOf(dirInvalid), stopsMap)
            assertEquals(
                "Invalid timeOfTrip='$invalidTrip' should fall back to ~40 min (4 buses with 10 min headway)",
                4,
                invalidTracker.busesForRoute(31, 0, 1_750_000_000_000L).size
            )
        }
    }

    @Test
    fun real118RouteBaselineProducesValidFleetAndSynchronizedStopEtas24x7() = runBlocking {
        val data = AssetDataRepository(::readTestBaselineResource).loadBaseline()
        assertEquals(118, data.routes.size)

        val tracker = SimulatedBusTracker.from(data)
        val stationIndex = StationIndex(data)
        val daytime = Instant.parse("2026-06-15T03:30:00Z").toEpochMilli() // 10:30 ICT
        val lateNight = Instant.parse("2026-06-15T19:00:00Z").toEpochMilli() // 02:00 ICT

        for (nowMillis in listOf(daytime, lateNight)) {
            for (route in data.routes) {
                val outbound = tracker.busesForRoute(route.id, directionIndex = 0, nowMillis = nowMillis)
                val inbound = tracker.busesForRoute(route.id, directionIndex = 1, nowMillis = nowMillis)
                val combined = tracker.busesForRoute(route.id, directionIndex = null, nowMillis = nowMillis)

                assertTrue("Route ${route.routeNo} outbound fleet ${outbound.size} outside 2..6", outbound.size in 2..6)
                assertTrue("Route ${route.routeNo} inbound fleet ${inbound.size} outside 2..6", inbound.size in 2..6)
                assertEquals(outbound.size + inbound.size, combined.size)

                for (bus in combined) {
                    assertTrue("Lat out of HCMC bounds for route ${route.routeNo}: ${bus.position}", bus.position.latitude in 9.5..12.0)
                    assertTrue("Lng out of HCMC bounds for route ${route.routeNo}: ${bus.position}", bus.position.longitude in 105.5..107.8)
                    assertTrue("Bearing out of [0,360): ${bus.bearingDegrees}", bus.bearingDegrees >= 0f && bus.bearingDegrees < 360f)
                    val stopId = bus.dwellingStopId
                    if (bus.isDwelling && stopId != null) {
                        val eta = tracker.nextEtaForStop(stopId, route.id, nowMillis)!!
                        assertEquals("Dwelling bus at stop $stopId on route ${route.routeNo} must have 0s ETA", 0, eta.secondsUntilArrival)
                        assertTrue(eta.isDwellingAtStop)
                    }
                }
            }
        }

        // Hub stop 35 (Bến xe buýt Sài Gòn): ETAs must match every serving route from StationIndex
        val expectedRouteIds = stationIndex.services(35).map { it.route.id }.toSet()
        val hubEtas = tracker.nextEtasForStop(35, lateNight)
        assertEquals(expectedRouteIds, hubEtas.keys)
        assertTrue(hubEtas.values.all { it.secondsUntilArrival >= 0 && it.stopId == 35 })
    }

    @Test
    fun clampsMalformedHugeTimeOfTripWithoutIntOverflow() {
        val stopA = testStop(1, 10.770, 106.700)
        val stopB = testStop(2, 10.780, 106.700)
        val routeHuge = testRoute(
            id = 99,
            headway = Headway(10, 10),
            timeOfTrip = "999999999",
            directionIds = listOf("R99:0")
        )
        val dirHuge = RouteDirection(
            id = "R99:0",
            routeId = 99,
            direction = 0,
            name = "A → B",
            visits = listOf(
                StopVisit(1, 1, ShapeSegment(emptyList(), 0.0)),
                StopVisit(2, 2, straightSegment(stopA, stopB))
            )
        )
        val tracker = SimulatedBusTracker.forRoute(routeHuge, listOf(dirHuge), mapOf(1 to stopA, 2 to stopB))
        val eta = tracker.nextEtaForStop(stopId = 1, routeId = 99, nowMillis = 1_750_000_000_000L)!!
        assertTrue(
            "Huge timeOfTrip must clamp cleanly without Int overflow (got ${eta.secondsUntilArrival}s)",
            eta.secondsUntilArrival in 0..21_600
        )
        assertEquals(6, tracker.busesForRoute(99, 0, 1_750_000_000_000L).size)
    }

    @Test
    fun headwayAverageMinutesAndEtaArrivingSoonThresholdStayConsistent() {
        assertEquals(12.5, Headway(10, 15).averageMinutes(), 1e-6)
        assertEquals(10.0, Headway(10, 10).averageMinutes(), 1e-6)
        assertEquals(8.0, Headway(8, 0).averageMinutes(), 1e-6)
        assertEquals(12.0, Headway(0, 12).averageMinutes(), 1e-6)
        assertEquals(15.0, Headway(0, 0).averageMinutes(), 1e-6)
        assertEquals(20.0, Headway(-1, -1).averageMinutes(defaultMinutes = 20.0), 1e-6)

        assertEquals(60, SIMULATED_ARRIVING_SOON_THRESHOLD_SECONDS)
        assertTrue(SimulatedStopEta(1, 1, 0, secondsUntilArrival = 0, isDwellingAtStop = true).isArrivingSoon)
        assertTrue(SimulatedStopEta(1, 1, 0, secondsUntilArrival = 59, isDwellingAtStop = false).isArrivingSoon)
        assertFalse(SimulatedStopEta(1, 1, 0, secondsUntilArrival = 60, isDwellingAtStop = false).isArrivingSoon)
    }

    @Test
    fun stopEtaQueriesCompileOnlyLightweightSchedulesWithoutScanningPolylineGeometry() = runBlocking {
        val data = AssetDataRepository(::readTestBaselineResource).loadBaseline()
        val tracker = SimulatedBusTracker.from(data)
        val probeTime = Instant.parse("2026-06-15T03:30:00Z").toEpochMilli()

        // Querying all ETAs at major hub stop 35 must compile lightweight schedules ONLY (zero geometry compilation)
        val hubEtas = tracker.nextEtasForStop(35, probeTime)
        assertTrue("Expected multiple route ETAs at hub stop 35", hubEtas.size >= 5)
        assertTrue("Expected lightweight schedules to be compiled", tracker.compiledScheduleCountForTest() >= hubEtas.size)
        assertEquals(
            "Stop ETA queries must NOT compile full polyline geometry",
            0,
            tracker.compiledGeometryCountForTest()
        )

        // Calling busesForRoute lazily compiles geometry for ONLY the requested route
        val route01 = data.routes.single { it.routeNo == "01" }
        val outbound = tracker.busesForRoute(route01.id, directionIndex = 0, nowMillis = probeTime)
        assertTrue(outbound.isNotEmpty())
        assertEquals(1, tracker.compiledGeometryCountForTest())

        // Schedule and geometry remain 100% synchronized: every dwelling bus still yields ETA == 0s
        for (sec in 0 until 600) {
            val t = probeTime + sec * 1_000L
            val buses = tracker.busesForRoute(route01.id, directionIndex = 0, nowMillis = t)
            for (bus in buses) {
                val stopId = bus.dwellingStopId
                if (bus.isDwelling && stopId != null) {
                    val eta = tracker.nextEtaForStop(stopId, route01.id, t)!!
                    assertEquals(0, eta.secondsUntilArrival)
                    assertTrue(eta.isDwellingAtStop)
                    assertTrue(eta.isArrivingSoon)
                }
            }
        }
    }
}
