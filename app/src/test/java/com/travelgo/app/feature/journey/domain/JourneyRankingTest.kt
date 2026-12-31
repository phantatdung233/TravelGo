package com.travelgo.app.feature.journey.domain

import com.travelgo.app.core.model.LatLng
import org.junit.Assert.assertEquals
import org.junit.Test

class JourneyRankingTest {

    @Test
    fun fewestTransfersRankingSortsByTransfersThenDurationThenWalkMeters() {
        val walkLeg100 = Leg.Walk(LatLng(10.7, 106.7), LatLng(10.701, 106.7), emptyList(), 100.0, 80)
        val walkLeg350 = Leg.Walk(LatLng(10.7, 106.7), LatLng(10.703, 106.7), emptyList(), 350.0, 280)
        val ride10km = Leg.Ride(
            routeId = 1,
            directionId = "R1:0",
            boardStationId = 1,
            alightStationId = 2,
            stopCount = 5,
            geometry = emptyList(),
            fareVnd = 7000,
            distanceMeters = 10_000.0
        )

        val directLongWalk = Plan(
            legs = listOf(walkLeg350, ride10km),
            totalSeconds = 2100,
            transferCount = 0,
            walkMeters = 350.0,
            fare = PlanFare(7000, listOf(7000))
        )
        val directFaster = Plan(
            legs = listOf(walkLeg100, ride10km),
            totalSeconds = 1800,
            transferCount = 0,
            walkMeters = 100.0,
            fare = PlanFare(7000, listOf(7000))
        )
        val transferFastest = Plan(
            legs = listOf(walkLeg100, ride10km),
            totalSeconds = 1500,
            transferCount = 1,
            walkMeters = 100.0,
            fare = PlanFare(12000, listOf(6000, 6000))
        )

        val ranked = listOf(transferFastest, directLongWalk, directFaster).rankedBy(RankingMode.FEWEST_TRANSFERS)
        assertEquals(listOf(directFaster, directLongWalk, transferFastest), ranked)
        assertEquals(10_350.0, directLongWalk.totalDistanceMeters, 1e-6)
        assertEquals("10,4 km", formatPlanDistance(directLongWalk.totalDistanceMeters))
        assertEquals("450 m", formatPlanDistance(450.0))
    }
}
