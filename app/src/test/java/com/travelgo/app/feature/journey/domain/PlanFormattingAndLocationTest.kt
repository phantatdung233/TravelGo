package com.travelgo.app.feature.journey.domain

import com.travelgo.app.core.domain.CURRENT_LOCATION_MAX_AGE_MS
import com.travelgo.app.core.domain.LocationFix
import com.travelgo.app.core.domain.isFreshAt
import com.travelgo.app.core.model.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanFormattingAndLocationTest {

    @Test
    fun formatPlanDurationRoundsAndClampsToOneMinute() {
        assertEquals("≈ 1 phút (ước tính)", formatPlanDuration(0))
        assertEquals("≈ 1 phút (ước tính)", formatPlanDuration(25))
        assertEquals("≈ 2 phút (ước tính)", formatPlanDuration(90))
        assertEquals("≈ 25 phút (ước tính)", formatPlanDuration(1500))
    }

    @Test
    fun formatPlanTransfersFormatsDirectAndTransferCounts() {
        assertEquals("Đi thẳng · 0 lần chuyển tuyến", formatPlanTransfers(0))
        assertEquals("1 lần chuyển tuyến", formatPlanTransfers(1))
    }

    @Test
    fun formatPlanWalkRoundsMeters() {
        assertEquals("Đi bộ 0 m", formatPlanWalk(0.0))
        assertEquals("Đi bộ 346 m", formatPlanWalk(345.6))
    }

    @Test
    fun formatPlanFareSumsSingleAndMultiLegFares() {
        val single = summarizeFares(listOf(7000))
        assertEquals("7.000đ", formatPlanFare(single))

        val twoLegs = summarizeFares(listOf(7000, 7000))
        assertEquals("14.000đ", formatPlanFare(twoLegs))
    }

    @Test
    fun planRouteNumbersResolvesRideLegsAndFallsBackToId() {
        val plan = Plan(
            legs = listOf(
                Leg.Walk(LatLng(10.77, 106.69), LatLng(10.771, 106.691), emptyList(), 120.0, 90),
                Leg.Ride(1, "1-0", 10, 20, 4, emptyList(), fareVnd = 7000),
                Leg.Walk(LatLng(10.78, 106.70), LatLng(10.781, 106.701), emptyList(), 80.0, 60),
                Leg.Ride(999, "999-0", 21, 30, 3, emptyList(), fareVnd = 7000)
            ),
            totalSeconds = 900,
            transferCount = 1,
            walkMeters = 200.0,
            fare = summarizeFares(listOf(7000, 7000))
        )

        assertEquals(listOf("01", "#999"), plan.routeNumbers(mapOf(1 to "01")))
    }

    @Test
    fun locationFixIsFreshOnlyWithinFiveMinuteWindow() {
        val base = 1_000_000L
        val fix = LocationFix(LatLng(10.7769, 106.7009), base)
        assertTrue(fix.isFreshAt(base))
        assertTrue(fix.isFreshAt(base + CURRENT_LOCATION_MAX_AGE_MS - 1_000L))
        assertTrue(fix.isFreshAt(base + CURRENT_LOCATION_MAX_AGE_MS))
        assertFalse(fix.isFreshAt(base + CURRENT_LOCATION_MAX_AGE_MS + 1L))
        assertFalse(fix.isFreshAt(base - 1L))
        assertFalse(LocationFix(LatLng(10.7769, 106.7009), -1L).isFreshAt(1_000L))
    }
}
