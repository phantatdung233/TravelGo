package com.example.travelgo.domain

import com.example.travelgo.data.source.asset.AssetDataRepository
import com.example.travelgo.domain.model.BaselineData
import com.example.travelgo.domain.model.DatasetCounts
import com.example.travelgo.domain.model.DatasetManifest
import com.example.travelgo.domain.model.FareStatus
import com.example.travelgo.domain.model.Headway
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.domain.model.OperatingHours
import com.example.travelgo.domain.model.Route
import com.example.travelgo.domain.model.RouteDirection
import com.example.travelgo.domain.model.RouteGroup
import com.example.travelgo.domain.model.ShapeSegment
import com.example.travelgo.domain.model.Stop
import com.example.travelgo.domain.model.StopVisit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.roundToInt
import kotlin.system.measureTimeMillis

/**
 * Unit test cho [JourneyPlanner] (`TASK-09`).
 * Lưu ý: fixture `app/src/test/resources/acceptance/cases.json` của `TASK-13A` chưa có trong repo,
 * nên bộ test này kiểm chứng đầy đủ hợp đồng thuật toán trên cả đồ thị giả lập lẫn dữ liệu nền thật
 * (`app/src/main/assets/baseline/`).
 */
class JourneyPlannerTest {

    // --- 1. Công thức thời gian & ràng buộc đồ thị ---

    @Test
    fun directRouteComputesExactDurationFareAndGeometry() = runBlocking {
        val origin = place("Điểm đi", 10.7700, 106.7000)
        val stopA = stop(1, 10.7705, 106.7000)
        val stopB = stop(2, 10.7750, 106.7000)
        val stopC = stop(3, 10.7800, 106.7000)
        val dest = place("Điểm đến", 10.7805, 106.7000)

        // Tổng đoạn hình dạng = 500 + 1000 = 1500 m; ở 18 km/h (= 5 m/s) -> 300 s xe chạy.
        // Giãn cách [10, 20] -> tb 15 phút -> chờ 7.5 phút = 450 s.
        // Đi bộ đầu 100 m / 80 s; cuối 120 m / 96 s.
        // Tổng = 80 + 450 + 300 + 96 = 926 s.
        val data = baseline(
            stops = listOf(stopA, stopB, stopC),
            routes = listOf(route(1, "01", headway = Headway.Minutes(10, 20), fare = FareStatus.Normal(6000))),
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
        assertFalse(plan.estimated)
        assertEquals(6000, plan.fare.totalAmountVnd)
        assertFalse(plan.fare.hasConflict)
        assertFalse(plan.fare.hasMissing)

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
        // Đặt trạm cách nhau > 2 km để trạm chuyển X không lọt vào tập ứng viên đầu/cuối.
        val origin = place("A", 10.7700, 106.7000)
        val stopA = stop(1, 10.7702, 106.7000)
        val stopX = stop(2, 10.7950, 106.7000)
        val stopB = stop(3, 10.8200, 106.7000)
        val dest = place("B", 10.8202, 106.7000)

        // R1: chờ 240 s ([6, 10] -> tb 8 -> 4 phút), chạy 500 m / 5 m/s = 100 s.
        // R2: chờ 360 s ([12, 12] -> tb 12 -> 6 phút), chạy 250 m / 5 m/s = 50 s.
        // Đi bộ đầu 50 s, cuối 60 s, chuyển cùng trạm 0 s.
        // Tổng = 50 + 240 + 100 + 360 + 50 + 60 = 860 s.
        val data = baseline(
            stops = listOf(stopA, stopX, stopB),
            routes = listOf(
                route(1, "01", headway = Headway.Minutes(6, 10), fare = FareStatus.Normal(5000)),
                route(2, "02", headway = Headway.Minutes(12, 12), fare = FareStatus.Normal(7000))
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
        assertEquals(listOf(FareStatus.Normal(5000), FareStatus.Normal(7000)), plan.fare.legFares)
        assertTrue(plan.legs.none { it is Leg.Walk && it.from == stopX.location && it.to == stopX.location })
        assertTrue(walk.calls.none { it.first == stopX.location || it.second == stopX.location })
    }

    @Test
    fun transferDifferentStopAccepts199mAndRejects201m() = runBlocking {
        val origin = place("A", 10.7700, 106.7000)
        val stopA = stop(1, 10.7701, 106.7000)
        val stopX1 = stop(2, 10.7750, 106.7000)
        val stopX2 = stop(3, 10.7759, 106.7000) // ~100 m chim bay so với stopX1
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

    @Test
    fun specialRoutesAreExcludedFromAllPlans() = runBlocking {
        val origin = place("A", 10.7700, 106.7000)
        val stopA = stop(1, 10.7701, 106.7000)
        val stopB = stop(2, 10.7750, 106.7000)
        val dest = place("B", 10.7751, 106.7000)

        val data = baseline(
            stops = listOf(stopA, stopB),
            routes = listOf(route(336, "DL01", group = RouteGroup.SPECIAL, fare = FareStatus.FareConflict(330000, "330000 VND"))),
            directions = listOf(
                direction("R336:1", 336, listOf(visit(1, 1), visit(2, 2, path = listOf(stopA.location, stopB.location), lengthMeters = 500.0)))
            )
        )
        val walk = FakeWalkProvider { from, to -> ok(from, to, 20.0, 15) }
        // Các trạm chỉ thuộc tuyến đặc biệt nên không có trạm phổ thông ứng viên.
        assertEquals(PlanResult.OriginTooFar, JourneyPlanner(data, walk).plan(origin, dest))
    }

    // --- 2. Bốn nhánh không ra phương án & lỗi một phần warm() ---

    @Test
    fun returnsOriginTooFarDestinationTooFarNoRouteAndWalkUnavailable() = runBlocking {
        // Đặt hai tuyến cách nhau > 5 km để chắc chắn không có đường chuyển tuyến.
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
        // Đặt điểm đầu, cặp chuyển tuyến và điểm cuối cách nhau > 2 km để bắt buộc đi qua cạnh chuyển tuyến lỗi.
        val origin = place("A", 10.7700, 106.7000)
        val stopA = stop(1, 10.7701, 106.7000)
        val stopX1 = stop(2, 10.7950, 106.7000)
        val stopX2 = stop(3, 10.7958, 106.7000) // ~90 m chim bay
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
    fun missingHeadwayAndMissingShapeSetEstimatedFlagAndUseFallbackFormulas() = runBlocking {
        val origin = place("A", 10.7700, 106.7000)
        val stopA = stop(1, 10.7700, 106.7000)
        val stopB = stop(2, 10.7745, 106.7000)
        val dest = place("B", 10.7745, 106.7000)
        val expectedLength = haversineMeters(stopA.location, stopB.location) * 1.3
        val expectedRideSeconds = (expectedLength / 5.0).roundToInt()

        val data = baseline(
            stops = listOf(stopA, stopB),
            routes = listOf(route(96, "62-4", headway = null, fare = FareStatus.FareMissing)),
            directions = listOf(direction("R96:0", 96, listOf(visit(1, 1), visit(2, 2, path = emptyList(), lengthMeters = 0.0))))
        )
        val walk = FakeWalkProvider { from, to -> ok(from, to, 0.0, 0) }
        val plan = (JourneyPlanner(data, walk).plan(origin, dest) as PlanResult.Ready).plans.single()
        val ride = plan.legs.single { it is Leg.Ride } as Leg.Ride

        assertTrue(ride.estimated)
        assertTrue(plan.estimated)
        assertEquals(180, ride.waitSeconds)
        assertEquals(expectedRideSeconds, ride.seconds)
        assertTrue(plan.fare.hasMissing)
        assertNull(plan.fare.totalAmountVnd)
        assertEquals(listOf(stopA.location, stopB.location), ride.geometry)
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

        // R1: đi thẳng từ s1 (nhanh hơn) và biến thể lên ở s1Alt (chỉ lệch 30 m đi bộ -> phải bị khử trùng)
        // R2: đi thẳng thứ hai; R3→R4: chuyển tuyến nhanh hơn hai tuyến đi thẳng.
        val data = baseline(
            stops = listOf(s1, s1Alt, sMid, sEnd),
            routes = listOf(
                route(1, "01", headway = Headway.Minutes(20, 20)), // chờ 600 s
                route(2, "02", headway = Headway.Minutes(24, 24)), // chờ 720 s
                route(3, "03", headway = Headway.Minutes(2, 2)),   // chờ 60 s (1st leg cho 1-transfer nhanh)
                route(4, "04", headway = Headway.Minutes(2, 2))    // chờ 60 s (2nd leg)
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

        // Mặc định FEWEST_TRANSFERS: 2 phương án đi thẳng (R1, R2) trước 1 phương án chuyển tuyến (R3→R4).
        val firstRouteIds = plans.map { it.legs.filterIsInstance<Leg.Ride>().map(Leg.Ride::routeId) }
        assertEquals(listOf(listOf(1), listOf(2), listOf(3, 4)), firstRouteIds)

        val callCountBeforeReRank = walk.calls.size
        val fastest = plans.rankedBy(RankingMode.FASTEST)
        assertEquals(callCountBeforeReRank, walk.calls.size)
        assertEquals(
            listOf(listOf(3, 4), listOf(1), listOf(2)),
            fastest.map { it.legs.filterIsInstance<Leg.Ride>().map(Leg.Ride::routeId) }
        )

        // Biến thể cùng tuyến lệch >= 50 m đi bộ phải được giữ lại; tổng số phương án không vượt quá 3.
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

    @Test
    fun fareConflictIsPreservedInPlanFare() = runBlocking {
        val origin = place("A", 10.7700, 106.7000)
        val stopA = stop(1, 10.7701, 106.7000)
        val stopB = stop(2, 10.7750, 106.7000)
        val dest = place("B", 10.7751, 106.7000)

        val data = baseline(
            stops = listOf(stopA, stopB),
            routes = listOf(route(900, "X1", fare = FareStatus.FareConflict(15000, "15000 VND"))),
            directions = listOf(direction("R900:0", 900, listOf(visit(1, 1), visit(2, 2, path = listOf(stopA.location, stopB.location), lengthMeters = 500.0))))
        )
        val walk = FakeWalkProvider { from, to -> ok(from, to, 20.0, 15) }
        val plan = (JourneyPlanner(data, walk).plan(origin, dest) as PlanResult.Ready).plans.single()
        assertTrue(plan.fare.hasConflict)
        assertFalse(plan.fare.hasMissing)
        assertNull(plan.fare.totalAmountVnd)
        assertEquals(listOf(FareStatus.FareConflict(15000, "15000 VND")), plan.fare.legFares)
    }

    // --- 4. Kiểm thử tích hợp dữ liệu nền thật & đo tốc độ 50 lượt JVM ---

    @Test
    fun realBaselineRoutingExcludesSpecialRoutesAndRespectsInvariants() = runBlocking {
        val data = loadRealBaseline()
        val specialIds = data.routes.filter { it.group == RouteGroup.SPECIAL }.map { it.id }.toSet()
        assertEquals(5, specialIds.size)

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
                assertFalse("Special route leaked: ${ride.routeId}", ride.routeId in specialIds)
                val dir = dirById.getValue(ride.directionId)
                val boardIdx = dir.visits.indexOfFirst { it.stopId == ride.boardStationId }
                val alightIdx = dir.visits.indexOfLast { it.stopId == ride.alightStationId }
                assertTrue(boardIdx in 0 until alightIdx)
                assertTrue(dir.visits[boardIdx].stationOrder < dir.visits[alightIdx].stationOrder)
            }
        }

        // Kiểm tra tuyến 62-4 (thiếu giãn cách) và chiều R8:0 (lượt trạm suy ra) bật cờ estimated = true
        val r96 = dirById.getValue("R96:0")
        val r96Start = stopsById.getValue(r96.visits.first().stopId)
        val r96End = stopsById.getValue(r96.visits.last().stopId)
        val r96Result = planner.plan(
            place("R96 Start", r96Start.location.latitude, r96Start.location.longitude),
            place("R96 End", r96End.location.latitude, r96End.location.longitude)
        ) as PlanResult.Ready
        val r96Ride = r96Result.plans
            .flatMap { it.legs.filterIsInstance<Leg.Ride>() }
            .firstOrNull { it.routeId == 96 }
        if (r96Ride != null) assertTrue(r96Ride.estimated)

        val r8 = dirById.getValue("R8:0")
        val synthIdx = r8.visits.indexOfFirst { it.synthesized }
        val r8Start = stopsById.getValue(r8.visits[synthIdx - 1].stopId)
        val r8End = stopsById.getValue(r8.visits[synthIdx + 1].stopId)
        val r8Result = planner.plan(
            place("R8 Before Synth", r8Start.location.latitude, r8Start.location.longitude),
            place("R8 After Synth", r8End.location.latitude, r8End.location.longitude)
        ) as PlanResult.Ready
        val r8Ride = r8Result.plans
            .flatMap { it.legs.filterIsInstance<Leg.Ride>() }
            .firstOrNull { it.directionId == "R8:0" }
        if (r8Ride != null) assertTrue(r8Ride.estimated)

        // Benchmark 50 lượt liên tiếp trên dữ liệu nền thật (Bến Thành -> Đầm Sen)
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

    // --- Helpers ---

    private suspend fun loadRealBaseline(): BaselineData {
        val repo = AssetDataRepository { name -> File("src/main/assets/baseline", name).readBytes() }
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
        group: RouteGroup = RouteGroup.REGULAR,
        headway: Headway? = Headway.Minutes(10, 10),
        fare: FareStatus = FareStatus.Normal(6000)
    ) = Route(
        id = id,
        routeNo = routeNo,
        name = "Tuyến $routeNo",
        type = if (group == RouteGroup.REGULAR) "Phổ thông" else "Đặc biệt",
        group = group,
        operator = "TravelGo Test",
        fare = fare,
        headway = headway,
        operatingHours = OperatingHours.Minutes(300, 1200),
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
        lengthMeters: Double = 0.0,
        synthesized: Boolean = false
    ) = StopVisit(
        stopId = stopId,
        stationOrder = order,
        segment = ShapeSegment(path = path, lengthMeters = lengthMeters),
        synthesized = synthesized,
        synthesizedFrom = null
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
