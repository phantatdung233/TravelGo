package com.example.travelgo.acceptance

import com.example.travelgo.domain.JourneyPlanner
import com.example.travelgo.domain.Leg
import com.example.travelgo.domain.PlacePoint
import com.example.travelgo.domain.PlaceSource
import com.example.travelgo.domain.Plan
import com.example.travelgo.domain.PlanResult
import com.example.travelgo.domain.RankingMode
import com.example.travelgo.domain.model.BaselineData
import com.example.travelgo.domain.model.Route
import com.example.travelgo.domain.model.RouteDirection
import com.example.travelgo.domain.model.RouteGroup
import com.example.travelgo.domain.model.Stop
import com.example.travelgo.domain.rankedBy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.math.abs

/**
 * Parameterized test kiểm chứng đầu–cuối 20/20 ca chính thức + 2 ca biên (`TASK-13B`, #46)
 * trên `JourneyPlanner` với fixture `acceptance/cases.json` của `TASK-13A` (#55).
 */
@RunWith(Parameterized::class)
class AcceptanceRoutingParameterizedTest(
    @Suppress("unused") private val caseId: String,
    private val testCase: AcceptanceCase
) {
    @Test
    fun plannerMatchesAcceptanceOracleAndPreservesInvariants() = runBlocking {
        val origin = PlacePoint(
            name = testCase.origin.name,
            lat = testCase.origin.lat,
            lng = testCase.origin.lng,
            source = PlaceSource.MapPin
        )
        val destination = PlacePoint(
            name = testCase.destination.name,
            lat = testCase.destination.lat,
            lng = testCase.destination.lng,
            source = PlaceSource.MapPin
        )

        val result = planner.plan(origin, destination)

        when (testCase.category) {
            CaseCategory.DIRECT -> {
                assertTrue("${testCase.id}: expected Ready, got $result", result is PlanResult.Ready)
                val plans = (result as PlanResult.Ready).plans
                assertTrue("${testCase.id}: plans count must be in 1..3", plans.size in 1..3)
                assertAllPlanInvariants(plans)

                val first = plans.first()
                assertEquals("${testCase.id}: first plan must be direct", 0, first.transferCount)
                val firstRide = first.legs.filterIsInstance<Leg.Ride>().single()
                val matchesOracle = testCase.acceptableRoutes.any { option ->
                    option.legs.size == 1 &&
                        option.legs.single().routeId == firstRide.routeId &&
                        option.legs.single().directionId == firstRide.directionId
                }
                assertTrue(
                    "${testCase.id}: direct plan (${firstRide.routeId}, ${firstRide.directionId}) not in oracle ${testCase.acceptableRoutes}",
                    matchesOracle
                )
            }

            CaseCategory.ONE_TRANSFER -> {
                assertTrue("${testCase.id}: expected Ready, got $result", result is PlanResult.Ready)
                val plans = (result as PlanResult.Ready).plans
                assertTrue("${testCase.id}: plans count must be in 1..3", plans.size in 1..3)
                assertAllPlanInvariants(plans)

                val first = plans.first()
                assertEquals("${testCase.id}: first plan must use 1 transfer", 1, first.transferCount)
                val rides = first.legs.filterIsInstance<Leg.Ride>()
                assertEquals(2, rides.size)
                val matchesOracle = testCase.acceptableRoutes.any { option ->
                    option.legs.size == 2 &&
                        option.legs[0].directionId == rides[0].directionId &&
                        option.legs[1].directionId == rides[1].directionId &&
                        option.legs[0].alightStationId == rides[0].alightStationId &&
                        option.legs[1].boardStationId == rides[1].boardStationId
                }
                assertTrue(
                    "${testCase.id}: transfer plan (${rides[0].directionId}@${rides[0].alightStationId} -> ${rides[1].directionId}@${rides[1].boardStationId}) not in oracle",
                    matchesOracle
                )
            }

            CaseCategory.NO_ROUTE -> {
                assertEquals("${testCase.id}: expected NoRoute", PlanResult.NoRoute, result)
            }

            CaseCategory.ORIGIN_TOO_FAR -> {
                assertEquals("${testCase.id}: expected OriginTooFar", PlanResult.OriginTooFar, result)
            }

            CaseCategory.DESTINATION_TOO_FAR -> {
                assertEquals("${testCase.id}: expected DestinationTooFar", PlanResult.DestinationTooFar, result)
            }
        }
    }

    private fun assertAllPlanInvariants(plans: List<Plan>) {
        for (plan in plans) {
            assertTrue("${testCase.id}: transferCount=${plan.transferCount} must be <= 1", plan.transferCount <= 1)
            val rides = plan.legs.filterIsInstance<Leg.Ride>()
            assertTrue("${testCase.id}: plan must contain at least one ride leg", rides.isNotEmpty())
            assertEquals(
                "${testCase.id}: transferCount must equal rides.size - 1",
                rides.size - 1,
                plan.transferCount
            )

            for (ride in rides) {
                val route = routesById[ride.routeId]
                assertTrue("${testCase.id}: routeId=${ride.routeId} must exist", route != null)
                assertEquals(
                    "${testCase.id}: special route ${ride.routeId} must never appear in plans",
                    RouteGroup.REGULAR,
                    route!!.group
                )

                val direction = directionsById[ride.directionId]
                assertTrue("${testCase.id}: directionId=${ride.directionId} must exist", direction != null)
                assertEquals(ride.routeId, direction!!.routeId)
                assertTrue("${testCase.id}: boardStationId=${ride.boardStationId} must exist", stopsById.containsKey(ride.boardStationId))
                assertTrue("${testCase.id}: alightStationId=${ride.alightStationId} must exist", stopsById.containsKey(ride.alightStationId))

                val boardIdx = direction.visits.indexOfFirst { it.stopId == ride.boardStationId }
                val alightIdx = direction.visits.indexOfLast { it.stopId == ride.alightStationId }
                assertTrue("${testCase.id}: board must precede alight in ${ride.directionId}", boardIdx in 0 until alightIdx)
                assertTrue(
                    "${testCase.id}: boardStationOrder must be < alightStationOrder",
                    direction.visits[boardIdx].stationOrder < direction.visits[alightIdx].stationOrder
                )
            }

            // FR-36: tổng thời gian ước tính nhất quán với tổng thời gian đi bộ + xe chạy + thời gian chờ.
            val sumSeconds = plan.legs.sumOf { leg ->
                when (leg) {
                    is Leg.Walk -> leg.seconds
                    is Leg.Ride -> leg.seconds + leg.waitSeconds
                }
            }
            assertTrue(
                "${testCase.id}: totalSeconds=${plan.totalSeconds} inconsistent with leg sum=$sumSeconds",
                abs(plan.totalSeconds - sumSeconds) <= plan.legs.size
            )
        }

        val fastest = plans.rankedBy(RankingMode.FASTEST)
        assertEquals(plans.size, fastest.size)
        assertTrue(
            "${testCase.id}: fastest ranking must be non-decreasing by totalSeconds",
            fastest.zipWithNext().all { (a, b) -> a.totalSeconds <= b.totalSeconds }
        )

        val fewest = plans.rankedBy(RankingMode.FEWEST_TRANSFERS)
        assertEquals(plans.size, fewest.size)
        assertTrue(
            "${testCase.id}: fewest-transfers ranking must be non-decreasing by transferCount",
            fewest.zipWithNext().all { (a, b) -> a.transferCount <= b.transferCount }
        )
    }

    companion object {
        private lateinit var baseline: BaselineData
        private lateinit var stopsById: Map<Int, Stop>
        private lateinit var routesById: Map<Int, Route>
        private lateinit var directionsById: Map<String, RouteDirection>
        private lateinit var planner: JourneyPlanner

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): Collection<Array<Any>> {
            val fixture = loadAcceptanceFixture()
            baseline = runBlocking { loadRealBaseline() }
            stopsById = baseline.stops.associateBy { it.id }
            routesById = baseline.routes.associateBy { it.id }
            directionsById = baseline.directions.associateBy { it.id }
            planner = JourneyPlanner(
                data = baseline,
                walk = deterministicAcceptanceWalkProvider(fixture.walkModel.distanceFactor)
            )
            return fixture.cases.map { case -> arrayOf(case.id, case) }
        }
    }
}
