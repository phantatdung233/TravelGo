package com.travelgo.app.feature.journey.domain

import com.travelgo.app.acceptance.readTestBaselineResource
import com.travelgo.app.core.baseline.AssetDataRepository
import com.travelgo.app.core.domain.haversineMeters
import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.DatasetCounts
import com.travelgo.app.core.model.DatasetManifest
import com.travelgo.app.core.model.Headway
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.OperatingHours
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.PlaceSource
import com.travelgo.app.core.model.Route
import com.travelgo.app.core.model.RouteDirection
import com.travelgo.app.core.model.ShapeSegment
import com.travelgo.app.core.model.Stop
import com.travelgo.app.core.model.StopVisit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.roundToInt
import kotlin.system.measureTimeMillis

class JourneyPlannerTest {

    // --- 1. Công thức thời gian & ràng buộc đồ thị ---

    @Test
    fun directRouteComputesExactDurationFareAndGeometry() = runBlocking {
        val origin = place("Điểm đi", 10.7700, 106.7000)
        val stopA = stop(1, 10.7705, 106.7000)
        val stopB = stop(2, 10.7750, 106.7000)
        val stopC = stop(3, 10.7800, 106.7000)
        val dest = place("Điểm đến", 10.7805, 106.7000)

        val data = baseline(
            stops = listOf(stopA, stopB, stopC),
            routes = listOf(route(1, "01", headway = Headway(10, 20), fareVnd = 6000)),
            directions = listOf(
                direction(
                    id = "R1:0",
                    routeId = 1,
                    visits = listOf(
                        visit(stopA.id, 1),
                        visit(stopB.id, 2, path = listOf(stopA.location, stopB.location), lengthMeters = 500.0),
                        visit(stopC.id, 3, path = listOf(stopB.location, stopC.location), lengthMeters = 1000.0)
                    )
                )
            )
        )
        val walk = FakeWalkProvider { from, to ->
            when {
                from == LatLng(origin.lat, origin.lng) && to == stopA.location -> ok(from, to, 100.0, 80)
                from == LatLng(dest.lat, dest.lng) && to == stopC.location -> ok(from, to, 120.0, 96)
                else -> WalkResult.Error(WalkErrorKind.NoRoute)
            }
        }

        val result = JourneyPlanner(data, walk).plan(origin, dest)
        assertTrue(result is PlanResult.Ready)
        val plan = (result as PlanResult.Ready).plans.single()
        assertEquals(0, plan.transferCount)
        assertEquals(926, plan.totalSeconds)
        assertEquals(220.0, plan.walkMeters, 1e-6)
        assertEquals(6000, plan.fare.totalAmountVnd)
        assertEquals(listOf(6000), plan.fare.legFaresVnd)

        assertEquals(3, plan.legs.size)
        val ride = plan.legs[1] as Leg.Ride
        assertEquals(1, ride.routeId)
        assertEquals("R1:0", ride.directionId)
        assertEquals(stopA.id, ride.boardStationId)
        assertEquals(stopC.id, ride.alightStationId)
        assertEquals(2, ride.stopCount)
        assertEquals(300, ride.seconds)
        assertEquals(450, ride.waitSeconds)
        assertEquals(listOf(stopA.location, stopB.location, stopC.location), ride.geometry)

        val endWalk = plan.legs[2] as Leg.Walk
        assertEquals(stopC.location, endWalk.from)
        assertEquals(LatLng(dest.lat, dest.lng), endWalk.to)
        assertEquals(listOf(stopC.location, LatLng(dest.lat, dest.lng)), endWalk.geometry)
    }

    @Test
    fun oneTransferAddsWaitTimeForSecondBoarding() = runBlocking {
        val origin = place("A", 10.7700, 106.7000)
        val stopA = stop(1, 10.7702, 106.7000)
        val stopX = stop(2, 10.7950, 106.7000)
        val stopB = stop(3, 10.8200, 106.7000)
        val dest = place("B", 10.8202, 106.7000)

        val data = baseline(
            stops = listOf(stopA, stopX, stopB),
            routes = listOf(
                route(1, "01", headway = Headway(6, 10), fareVnd = 5000),
                route(2, "02", headway = Headway(12, 12), fareVnd = 7000)
            ),
            directions = listOf(
                direction("R1:0", 1, listOf(visit(1, 1), visit(2, 2, lengthMeters = 500.0, path = listOf(stopA.location, stopX.location)))),
                direction("R2:0", 2, listOf(visit(2, 1), visit(3, 2, lengthMeters = 250.0, path = listOf(stopX.location, stopB.location))))
            )
        )
        val walk = FakeWalkProvider { from, to ->
            when {
                from == LatLng(origin.lat, origin.lng) && to == stopA.location -> ok(from, to, 60.0, 50)
                from == LatLng(dest.lat, dest.lng) && to == stopB.location -> ok(from, to, 75.0, 60)
                else -> error("Không được gọi WalkRouteProvider khi chuyển cùng trạm: $from -> $to")
            }
        }

        val result = JourneyPlanner(data, walk).plan(origin, dest) as PlanResult.Ready
        val plan = result.plans.single()
        assertEquals(1, plan.transferCount)
        assertEquals(860, plan.totalSeconds)
        assertEquals(135.0, plan.walkMeters, 1e-6)
        assertEquals(12000, plan.fare.totalAmountVnd)
        assertEquals(listOf(5000, 7000), plan.fare.legFaresVnd)
        assertTrue(plan.legs.none { it is Leg.Walk && it.from == stopX.location && it.to == stopX.location })
        assertTrue(walk.calls.none { it.first == stopX.location || it.second == stopX.location })
    }

    @Test
    fun transferDifferentStopAccepts199mAndRejects201m() = runBlocking {
        val origin = place("A", 10.7700, 106.7000)
        val stopA = stop(1, 10.7701, 106.7000)
        val stopX1 = stop(2, 10.7750, 106.7000)
        val stopX2 = stop(3, 10.7759, 106.7000)
        val stopB = stop(4, 10.7800, 106.7000)
        val dest = place("B", 10.7801, 106.7000)

        val data = baseline(
            stops = listOf(stopA, stopX1, stopX2, stopB),
            routes = listOf(route(1, "01"), route(2, "02")),
            directions = listOf(
                direction("R1:0", 1, listOf(visit(1, 1), visit(2, 2, path = listOf(stopA.location, stopX1.location), lengthMeters = 500.0))),
                direction("R2:0", 2, listOf(visit(3, 1), visit(4, 2, path = listOf(stopX2.location, stopB.location), lengthMeters = 500.0)))
            )
        )

        val walk199 = FakeWalkProvider { from, to ->
            when {
                from == LatLng(origin.lat, origin.lng) && to == stopA.location -> ok(from, to, 50.0, 40)
                from == LatLng(dest.lat, dest.lng) && to == stopB.location -> ok(from, to, 50.0, 40)
                from == stopX1.location && to == stopX2.location -> ok(from, to, 199.0, 160)
                else -> WalkResult.Error(WalkErrorKind.NoRoute)
            }
        }
        val accepted = JourneyPlanner(data, walk199).plan(origin, dest)
        assertTrue("199 m transfer must be accepted", accepted is PlanResult.Ready)
        assertEquals(299.0, (accepted as PlanResult.Ready).plans.single().walkMeters, 1e-6)

        val walk201 = FakeWalkProvider { from, to ->
            when {
                from == LatLng(origin.lat, origin.lng) && to == stopA.location -> ok(from, to, 50.0, 40)
                from == LatLng(dest.lat, dest.lng) && to == stopB.location -> ok(from, to, 50.0, 40)
                from == stopX1.location && to == stopX2.location -> ok(from, to, 201.0, 162)
                else -> WalkResult.Error(WalkErrorKind.NoRoute)
            }
        }
        assertEquals(PlanResult.NoRoute, JourneyPlanner(data, walk201).plan(origin, dest))
    }

    @Test
    fun endWalkBoundariesAccept799mAndReject801m() = runBlocking {
        val origin = place("A", 10.7700, 106.7000)
        val stopA = stop(1, 10.7740, 106.7000)
        val stopB = stop(2, 10.7800, 106.7000)
        val dest = place("B", 10.7840, 106.7000)

        val data = baseline(
            stops = listOf(stopA, stopB),
            routes = listOf(route(1, "01")),
            directions = listOf(
                direction("R1:0", 1, listOf(visit(1, 1), visit(2, 2, path = listOf(stopA.location, stopB.location), lengthMeters = 600.0)))
            )
        )

        val ok799 = FakeWalkProvider { from, to -> ok(from, to, 799.0, 600) }
        assertTrue(JourneyPlanner(data, ok799).plan(origin, dest) is PlanResult.Ready)

        val origin801 = FakeWalkProvider { from, to ->
            if (from == LatLng(origin.lat, origin.lng)) ok(from, to, 801.0, 610) else ok(from, to, 799.0, 600)
        }
        assertEquals(PlanResult.NoRoute, JourneyPlanner(data, origin801).plan(origin, dest))

        val dest801 = FakeWalkProvider { from, to ->
            if (from == LatLng(dest.lat, dest.lng)) ok(from, to, 801.0, 610) else ok(from, to, 799.0, 600)
        }
        assertEquals(PlanResult.NoRoute, JourneyPlanner(data, dest801).plan(origin, dest))
    }

    // --- 2. Bốn nhánh không ra phương án & lỗi một phần warm() ---

    @Test
    fun returnsOriginTooFarDestinationTooFarNoRouteAndWalkUnavailable() = runBlocking {
        val stopA = stop(1, 10.7700, 106.7000)
        val stopB = stop(2, 10.7750, 106.7000)
        val stopC = stop(3, 10.8200, 106.7000)
        val stopD = stop(4, 10.8250, 106.7000)

        val data = baseline(
            stops = listOf(stopA, stopB, stopC, stopD),
            routes = listOf(route(1, "01"), route(2, "02")),
            directions = listOf(
                direction("R1:0", 1, listOf(visit(1, 1), visit(2, 2, path = listOf(stopA.location, stopB.location), lengthMeters = 500.0))),
                direction("R2:0", 2, listOf(visit(3, 1), visit(4, 2, path = listOf(stopC.location, stopD.location), lengthMeters = 500.0)))
            )
        )
        val farPoint = place("Xa", 10.9000, 106.9000)
        val nearA = place("Gần A", 10.7701, 106.7000)
        val nearD = place("Gần D", 10.8251, 106.7000)

        val okWalk = FakeWalkProvider { from, to -> ok(from, to, 30.0, 25) }
        val planner = JourneyPlanner(data, okWalk)

        assertEquals(PlanResult.OriginTooFar, planner.plan(farPoint, nearD))
        assertEquals(PlanResult.DestinationTooFar, planner.plan(nearA, farPoint))
        assertEquals(PlanResult.NoRoute, planner.plan(nearA, nearD))

        val offlineWalk = FakeWalkProvider { _, _ -> WalkResult.Error(WalkErrorKind.Network) }
        assertEquals(PlanResult.WalkUnavailable, JourneyPlanner(data, offlineWalk).plan(nearA, nearD))
    }

    @Test
    fun partialWarmFailureStillReturnsValidAlternativePlan() = runBlocking {
        val origin = place("A", 10.7700, 106.7000)
        val stopA1 = stop(1, 10.7702, 106.7000)
        val stopA2 = stop(2, 10.7704, 106.7000)
        val stopB = stop(3, 10.7750, 106.7000)
        val dest = place("B", 10.7752, 106.7000)

        val data = baseline(
            stops = listOf(stopA1, stopA2, stopB),
            routes = listOf(route(1, "01"), route(2, "02")),
            directions = listOf(
                direction("R1:0", 1, listOf(visit(1, 1), visit(3, 2, path = listOf(stopA1.location, stopB.location), lengthMeters = 500.0))),
                direction("R2:0", 2, listOf(visit(2, 1), visit(3, 2, path = listOf(stopA2.location, stopB.location), lengthMeters = 450.0)))
            )
        )
        val walk = FakeWalkProvider { from, to ->
            when {
                from == LatLng(origin.lat, origin.lng) && to == stopA1.location -> WalkResult.Error(WalkErrorKind.Timeout)
                else -> ok(from, to, 40.0, 32)
            }
        }

        val result = JourneyPlanner(data, walk).plan(origin, dest) as PlanResult.Ready
        assertEquals(2, (result.plans.single().legs[1] as Leg.Ride).routeId)
    }

    @Test
    fun transferWalkNetworkErrorReturnsWalkUnavailableWhenNoOtherPath() = runBlocking {
        val origin = place("A", 10.7700, 106.7000)
        val stopA = stop(1, 10.7701, 106.7000)
        val stopX1 = stop(2, 10.7950, 106.7000)
        val stopX2 = stop(3, 10.7958, 106.7000)
        val stopB = stop(4, 10.8200, 106.7000)
        val dest = place("B", 10.8201, 106.7000)

        val data = baseline(
            stops = listOf(stopA, stopX1, stopX2, stopB),
            routes = listOf(route(1, "01"), route(2, "02")),
            directions = listOf(
                direction("R1:0", 1, listOf(visit(1, 1), visit(2, 2, path = listOf(stopA.location, stopX1.location), lengthMeters = 500.0))),
                direction("R2:0", 2, listOf(visit(3, 1), visit(4, 2, path = listOf(stopX2.location, stopB.location), lengthMeters = 500.0)))
            )
        )
        val walk = FakeWalkProvider { from, to ->
            if (from == stopX1.location && to == stopX2.location) WalkResult.Error(WalkErrorKind.Server)
            else ok(from, to, 30.0, 24)
        }

        assertEquals(PlanResult.WalkUnavailable, JourneyPlanner(data, walk).plan(origin, dest))
    }

    // --- 3. Ca biên dữ liệu & khử trùng / xếp hạng ---

    @Test
    fun sameStationOriginAndDestinationReturnsNoRouteWithoutLooping() = runBlocking {
        val stopA = stop(1, 10.7700, 106.7000)
        val stopB = stop(2, 10.7750, 106.7000)
        val data = baseline(
            stops = listOf(stopA, stopB),
            routes = listOf(route(1, "01")),
            directions = listOf(
                direction("R1:0", 1, listOf(visit(1, 1), visit(2, 2, path = listOf(stopA.location, stopB.location), lengthMeters = 500.0)))
            )
        )
        val walk = FakeWalkProvider { from, to -> ok(from, to, 0.0, 0) }
        val point = place("Trạm A", stopA.location.latitude, stopA.location.longitude)
        assertEquals(PlanResult.NoRoute, JourneyPlanner(data, walk).plan(point, point))
    }

    @Test
    fun consecutiveDuplicateStopIdAdvancesByOrderWithoutInfiniteLoop() = runBlocking {
        val stopA = stop(1, 10.7700, 106.7000)
        val stopB = stop(2, 10.7750, 106.7000)
        val data = baseline(
            stops = listOf(stopA, stopB),
            routes = listOf(route(1, "01")),
            directions = listOf(
                direction(
                    "R1:0",
                    1,
                    listOf(
                        visit(1, 1),
                        visit(1, 2, path = listOf(stopA.location, stopA.location), lengthMeters = 0.0),
                        visit(2, 3, path = listOf(stopA.location, stopB.location), lengthMeters = 500.0)
                    )
                )
            )
        )
        val origin = place("A", 10.7701, 106.7000)
        val dest = place("B", 10.7751, 106.7000)
        val walk = FakeWalkProvider { from, to -> ok(from, to, 20.0, 16) }

        val plan = (JourneyPlanner(data, walk).plan(origin, dest) as PlanResult.Ready).plans.single()
        val ride = plan.legs[1] as Leg.Ride
        assertEquals(stopA.id, ride.boardStationId)
        assertEquals(stopB.id, ride.alightStationId)
        assertEquals(1, ride.stopCount)
    }

    @Test
    fun dedupeDropsNearDuplicateWithin50mKeepsMaxThreeAndReRanksWithoutReplanning() = runBlocking {
        val origin = place("A", 10.7700, 106.7000)
        val dest = place("B", 10.7800, 106.7000)
        val s1 = stop(1, 10.7701, 106.7000)
        val s1Alt = stop(2, 10.7703, 106.7000)
        val sMid = stop(3, 10.7750, 106.7000)
        val sEnd = stop(4, 10.7799, 106.7000)

        val data = baseline(
            stops = listOf(s1, s1Alt, sMid, sEnd),
            routes = listOf(
                route(1, "01", headway = Headway(20, 20)),
                route(2, "02", headway = Headway(24, 24)),
                route(3, "03", headway = Headway(2, 2)),
                route(4, "04", headway = Headway(2, 2))
            ),
            directions = listOf(
                direction("R1:0", 1, listOf(visit(s1.id, 1), visit(sEnd.id, 2, path = listOf(s1.location, sEnd.location), lengthMeters = 1050.0))),
                direction("R1:1", 1, listOf(visit(s1Alt.id, 1), visit(sEnd.id, 2, path = listOf(s1Alt.location, sEnd.location), lengthMeters = 1000.0))),
                direction("R2:0", 2, listOf(visit(s1.id, 1), visit(sEnd.id, 2, path = listOf(s1.location, sEnd.location), lengthMeters = 1100.0))),
                direction("R3:0", 3, listOf(visit(s1.id, 1), visit(sMid.id, 2, path = listOf(s1.location, sMid.location), lengthMeters = 200.0))),
                direction("R4:0", 4, listOf(visit(sMid.id, 1), visit(sEnd.id, 2, path = listOf(sMid.location, sEnd.location), lengthMeters = 200.0)))
            )
        )
        val walk = FakeWalkProvider { from, to ->
            when {
                from == LatLng(origin.lat, origin.lng) && to == s1.location -> ok(from, to, 100.0, 80)
                from == LatLng(origin.lat, origin.lng) && to == s1Alt.location -> ok(from, to, 130.0, 104)
                from == LatLng(dest.lat, dest.lng) && to == sEnd.location -> ok(from, to, 100.0, 80)
                else -> WalkResult.Error(WalkErrorKind.NoRoute)
            }
        }

        val planner = JourneyPlanner(data, walk)
        val plans = (planner.plan(origin, dest) as PlanResult.Ready).plans
        assertEquals(3, plans.size)

        val firstRouteIds = plans.map { it.legs.filterIsInstance<Leg.Ride>().map(Leg.Ride::routeId) }
        assertEquals(listOf(listOf(1), listOf(2), listOf(3, 4)), firstRouteIds)

        val callCountBeforeReRank = walk.calls.size
        val fastest = plans.rankedBy(RankingMode.FASTEST)
        assertEquals(callCountBeforeReRank, walk.calls.size)
        assertEquals(
            listOf(listOf(3, 4), listOf(1), listOf(2)),
            fastest.map { it.legs.filterIsInstance<Leg.Ride>().map(Leg.Ride::routeId) }
        )

        val walk60 = FakeWalkProvider { from, to ->
            when {
                from == LatLng(origin.lat, origin.lng) && to == s1.location -> ok(from, to, 100.0, 80)
                from == LatLng(origin.lat, origin.lng) && to == s1Alt.location -> ok(from, to, 160.0, 128)
                from == LatLng(dest.lat, dest.lng) && to == sEnd.location -> ok(from, to, 100.0, 80)
                else -> WalkResult.Error(WalkErrorKind.NoRoute)
            }
        }
        val with60mDelta = (JourneyPlanner(data, walk60).plan(origin, dest) as PlanResult.Ready).plans
        assertEquals(3, with60mDelta.size)
        assertEquals(
            listOf(listOf(1), listOf(1), listOf(2)),
            with60mDelta.map { it.legs.filterIsInstance<Leg.Ride>().map(Leg.Ride::routeId) }
        )
    }

    // --- 4. Kiểm thử tích hợp dữ liệu nền thật & đo tốc độ 50 lượt JVM ---

    @Test
    fun realBaselineRoutingRespectsInvariantsAndBenchmark() = runBlocking {
        val data = loadRealBaseline()
        assertEquals(118, data.routes.size)

        val stopsById = data.stops.associateBy { it.id }
        val dirById = data.directions.associateBy { it.id }
        val r1 = dirById.getValue("R1:0")
        val boardStop = stopsById.getValue(r1.visits[2].stopId)
        val alightStop = stopsById.getValue(r1.visits[10].stopId)
        val origin = place("Điểm đi R1", boardStop.location.latitude, boardStop.location.longitude)
        val dest = place("Điểm đến R1", alightStop.location.latitude, alightStop.location.longitude)

        val walk = FakeWalkProvider { from, to ->
            val meters = haversineMeters(from, to) * 1.25
            ok(from, to, meters, (meters / 1.25).roundToInt())
        }
        val planner = JourneyPlanner(data, walk)
        val result = planner.plan(origin, dest)
        assertTrue("Expected Ready on real baseline data, got $result", result is PlanResult.Ready)
        val plans = (result as PlanResult.Ready).plans
        assertTrue(plans.size in 1..3)

        for (plan in plans) {
            assertTrue(plan.transferCount <= 1)
            val rides = plan.legs.filterIsInstance<Leg.Ride>()
            assertEquals(rides.size, rides.map { it.directionId }.distinct().size)
            for (ride in rides) {
                val dir = dirById.getValue(ride.directionId)
                val boardIdx = dir.visits.indexOfFirst { it.stopId == ride.boardStationId }
                val alightIdx = dir.visits.indexOfLast { it.stopId == ride.alightStationId }
                assertTrue(boardIdx in 0 until alightIdx)
                assertTrue(dir.visits[boardIdx].stationOrder < dir.visits[alightIdx].stationOrder)
                assertTrue(ride.fareVnd > 0)
            }
        }

        val benThanh = place("Chợ Bến Thành", 10.7721, 106.6983)
        val damSen = place("Đầm Sen", 10.7686, 106.6358)
        val durationsMs = LongArray(50)
        repeat(50) { index ->
            var runResult: PlanResult? = null
            durationsMs[index] = measureTimeMillis {
                runResult = planner.plan(benThanh, damSen)
            }
            assertTrue("Run $index expected Ready, got $runResult", runResult is PlanResult.Ready)
        }
        val sorted = durationsMs.sorted()
        val p50 = sorted[sorted.size / 2]
        val p95 = sorted[((sorted.size - 1) * 0.95).roundToInt()]
        val max = sorted.last()
        println(
            "JourneyPlanner 50-run benchmark (JVM ${System.getProperty("java.version")}, " +
                "${Runtime.getRuntime().availableProcessors()} CPUs): " +
                "p50=${p50}ms, p95=${p95}ms, max=${max}ms"
        )
        assertTrue("Expected every plan() run <= 3000 ms, got max=${max}ms", max <= 3000L)
    }

    @Test
    fun realBaselinePlanningAvoidsImpossibleEndWalksAndExcessiveTransferWalkCalls() = runBlocking {
        val data = loadRealBaseline()
        val benThanh = place("Chợ Bến Thành", 10.7721, 106.6983)
        val suoiTien = place("Suối Tiên", 10.8660, 106.8030)
        val landmark81 = place("Landmark 81", 10.7950, 106.7218)
        val tanSonNhat = place("Sân bay Tân Sơn Nhất", 10.8185, 106.6588)

        val directWalk = FakeWalkProvider { from, to ->
            val meters = haversineMeters(from, to) * 1.25
            ok(from, to, meters, (meters / 1.25).roundToInt())
        }
        val directResult = JourneyPlanner(data, directWalk).plan(benThanh, suoiTien)
        assertTrue("Expected Ready for BenThanh->SuoiTien, got $directResult", directResult is PlanResult.Ready)
        val uniqueDirectCalls = directWalk.calls.distinct().size
        assertTrue(
            "Expected <= 25 unique walk calls for BenThanh->SuoiTien (direct routes exist), got $uniqueDirectCalls",
            uniqueDirectCalls <= 25
        )

        val transferWalk = FakeWalkProvider { from, to ->
            val meters = haversineMeters(from, to) * 1.25
            ok(from, to, meters, (meters / 1.25).roundToInt())
        }
        val transferResult = JourneyPlanner(data, transferWalk).plan(landmark81, tanSonNhat)
        assertTrue("Expected Ready for Landmark81->TanSonNhat, got $transferResult", transferResult is PlanResult.Ready)
        val impossibleEndCalls = transferWalk.calls.count { (from, to) ->
            haversineMeters(from, to) > PlanningConfig.DEFAULT_MAX_END_WALK_METERS + 1e-6
        }
        assertEquals(
            "Must never call WalkRouteProvider for stops already > 800m straight line",
            0,
            impossibleEndCalls
        )
        val uniqueTransferCalls = transferWalk.calls.distinct().size
        assertTrue(
            "Expected <= 30 unique walk calls for Landmark81->TanSonNhat, got $uniqueTransferCalls",
            uniqueTransferCalls <= 30
        )
    }

    @Test
    fun lazyWalkVerificationKeepsColdLatencyAndWalkCallCountLow() = runBlocking {
        val data = loadRealBaseline()
        val benThanh = place("Chợ Bến Thành", 10.7721, 106.6983)
        val suoiTien = place("Suối Tiên", 10.8660, 106.8030)
        val landmark81 = place("Landmark 81", 10.7950, 106.7218)
        val tanSonNhat = place("Sân bay Tân Sơn Nhất", 10.8185, 106.6588)

        fun delayedWalk(): Pair<CopyOnWriteArrayList<Pair<LatLng, LatLng>>, WalkRouteProvider> {
            val calls = CopyOnWriteArrayList<Pair<LatLng, LatLng>>()
            val provider = object : WalkRouteProvider {
                override suspend fun route(from: LatLng, to: LatLng): WalkResult {
                    calls += from to to
                    kotlinx.coroutines.delay(100L)
                    val meters = haversineMeters(from, to) * 1.25
                    return ok(from, to, meters, (meters / 1.25).roundToInt())
                }
            }
            return calls to provider
        }

        val (directCalls, directProvider) = delayedWalk()
        lateinit var directResult: PlanResult
        val directMs = measureTimeMillis {
            directResult = JourneyPlanner(data, directProvider).plan(benThanh, suoiTien)
        }
        assertTrue("Expected Ready for BenThanh->SuoiTien, got $directResult", directResult is PlanResult.Ready)
        val uniqueDirect = directCalls.distinct().size
        println("PERF_COLD_WALK_DIRECT_MS=$directMs CALLS=$uniqueDirect")
        assertTrue(
            "Expected <= 10 unique walk calls for BenThanh->SuoiTien, got $uniqueDirect (took ${directMs}ms)",
            uniqueDirect <= 10
        )
        assertTrue(
            "Expected cold BenThanh->SuoiTien with 100ms RTT to finish in <= 380ms, took ${directMs}ms",
            directMs <= 380L
        )

        val (transferCalls, transferProvider) = delayedWalk()
        lateinit var transferResult: PlanResult
        val transferMs = measureTimeMillis {
            transferResult = JourneyPlanner(data, transferProvider).plan(landmark81, tanSonNhat)
        }
        assertTrue("Expected Ready for Landmark81->TanSonNhat, got $transferResult", transferResult is PlanResult.Ready)
        val uniqueTransfer = transferCalls.distinct().size
        println("PERF_COLD_WALK_TRANSFER_MS=$transferMs CALLS=$uniqueTransfer")
        assertTrue(
            "Expected <= 14 unique walk calls for Landmark81->TanSonNhat, got $uniqueTransfer (took ${transferMs}ms)",
            uniqueTransfer <= 14
        )
        assertTrue(
            "Expected cold Landmark81->TanSonNhat with 100ms RTT to finish in <= 480ms, took ${transferMs}ms",
            transferMs <= 480L
        )
    }

    @Test
    fun supportsThreeRouteChainWhenMaxTransfersIsTwo() = runBlocking {
        val origin = place("A", 10.7700, 106.7000)
        val s1 = stop(1, 10.7702, 106.7000)
        val s2 = stop(2, 10.7800, 106.7000)
        val s3 = stop(3, 10.7900, 106.7000)
        val s4 = stop(4, 10.8000, 106.7000)
        val dest = place("B", 10.8002, 106.7000)

        val data = baseline(
            stops = listOf(s1, s2, s3, s4),
            routes = listOf(route(1, "01"), route(2, "02"), route(3, "03")),
            directions = listOf(
                direction("R1:0", 1, listOf(visit(1, 1), visit(2, 2, path = listOf(s1.location, s2.location), lengthMeters = 500.0))),
                direction("R2:0", 2, listOf(visit(2, 1), visit(3, 2, path = listOf(s2.location, s3.location), lengthMeters = 500.0))),
                direction("R3:0", 3, listOf(visit(3, 1), visit(4, 2, path = listOf(s3.location, s4.location), lengthMeters = 500.0)))
            )
        )
        val walk = FakeWalkProvider { from, to -> ok(from, to, 40.0, 32) }

        assertEquals(PlanResult.NoRoute, JourneyPlanner(data, walk, PlanningConfig(maxTransfers = 0)).plan(origin, dest))
        assertEquals(PlanResult.NoRoute, JourneyPlanner(data, walk, PlanningConfig(maxTransfers = 1)).plan(origin, dest))

        val result = JourneyPlanner(data, walk, PlanningConfig(maxTransfers = 2)).plan(origin, dest)
        assertTrue("Expected Ready with 3 bus routes when maxTransfers=2, got $result", result is PlanResult.Ready)
        val plan = (result as PlanResult.Ready).plans.single()
        assertEquals(2, plan.transferCount)
        assertEquals(listOf(1, 2, 3), plan.legs.filterIsInstance<Leg.Ride>().map { it.routeId })
    }

    private suspend fun loadRealBaseline(): BaselineData {
        val repo = AssetDataRepository(::readTestBaselineResource)
        return repo.loadBaseline()
    }

    private fun place(name: String, lat: Double, lng: Double) =
        PlacePoint(name = name, lat = lat, lng = lng, source = PlaceSource.MapPin)

    private fun stop(id: Int, lat: Double, lng: Double) = Stop(
        id = id,
        name = "Trạm $id",
        address = "Địa chỉ $id",
        location = LatLng(lat, lng),
        searchKey = "tram $id"
    )

    private fun route(
        id: Int,
        routeNo: String,
        headway: Headway = Headway(10, 10),
        fareVnd: Int = 6000
    ) = Route(
        id = id,
        routeNo = routeNo,
        name = "Tuyến $routeNo",
        type = "Phổ thông - Có trợ giá",
        operator = "TravelGo Test",
        fareVnd = fareVnd,
        headway = headway,
        operatingHours = OperatingHours(300, 1200),
        timeOfTrip = "30",
        totalTrip = "40",
        timetableIn = "",
        timetableOut = "",
        directionIds = emptyList()
    )

    private fun visit(
        stopId: Int,
        order: Int,
        path: List<LatLng> = emptyList(),
        lengthMeters: Double = 0.0
    ) = StopVisit(
        stopId = stopId,
        stationOrder = order,
        segment = ShapeSegment(path = path, lengthMeters = lengthMeters)
    )

    private fun direction(id: String, routeId: Int, visits: List<StopVisit>) = RouteDirection(
        id = id,
        routeId = routeId,
        direction = 0,
        name = id,
        visits = visits
    )

    private fun baseline(
        stops: List<Stop>,
        routes: List<Route>,
        directions: List<RouteDirection>
    ) = BaselineData(
        manifest = DatasetManifest(
            version = "test",
            releasedAt = "2026-12-24T00:00:00+07:00",
            sizeBytes = 0L,
            files = emptyMap(),
            counts = DatasetCounts(routes.size, directions.size, stops.size, directions.sumOf { it.visits.size })
        ),
        stops = stops,
        directions = directions,
        routes = routes
    )

    private fun ok(from: LatLng, to: LatLng, meters: Double, seconds: Int) = WalkResult.Ok(
        geometry = listOf(from, to),
        distanceMeters = meters,
        durationSeconds = seconds,
        source = WalkSource.Cache,
        retrievedAt = 0L
    )

    private class FakeWalkProvider(
        private val responder: (LatLng, LatLng) -> WalkResult
    ) : WalkRouteProvider {
        val calls = CopyOnWriteArrayList<Pair<LatLng, LatLng>>()

        override suspend fun route(from: LatLng, to: LatLng): WalkResult {
            calls += from to to
            return responder(from, to)
        }
    }
}
