package com.example.travelgo.domain

import com.example.travelgo.domain.model.FareStatus
import com.example.travelgo.domain.model.LatLng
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
    fun formatPlanFareHandlesNormalMissingAndConflictBranches() {
        val singleNormal = summarizeFares(listOf(FareStatus.Normal(7000)))
        assertEquals(
            FormattedPlanFare.Normal("7.000đ"),
            formatPlanFare(singleNormal)
        )

        val twoNormal = summarizeFares(listOf(FareStatus.Normal(7000), FareStatus.Normal(7000)))
        assertEquals(
            FormattedPlanFare.Normal("14.000đ"),
            formatPlanFare(twoNormal)
        )

        val allMissing = summarizeFares(listOf(FareStatus.FareMissing))
        assertEquals(
            FormattedPlanFare.Missing("Chưa có dữ liệu giá vé"),
            formatPlanFare(allMissing)
        )

        val mixedMissing = summarizeFares(listOf(FareStatus.Normal(7000), FareStatus.FareMissing))
        assertEquals(
            FormattedPlanFare.Missing("7.000đ + Chưa có dữ liệu giá vé"),
            formatPlanFare(mixedMissing)
        )

        val singleConflict = summarizeFares(listOf(FareStatus.FareConflict(330000, "330000 VND")))
        assertEquals(
            FormattedPlanFare.Conflict("330000 VND · Dữ liệu giá vé chưa thống nhất"),
            formatPlanFare(singleConflict)
        )

        val mixedConflict = summarizeFares(
            listOf(FareStatus.Normal(7000), FareStatus.FareConflict(330000, "330000 VND"))
        )
        assertEquals(
            FormattedPlanFare.Conflict("7.000đ + 330000 VND · Dữ liệu giá vé chưa thống nhất"),
            formatPlanFare(mixedConflict)
        )
    }

    @Test
    fun planRouteNumbersResolvesRideLegsAndFallsBackToId() {
        val plan = Plan(
            legs = listOf(
                Leg.Walk(LatLng(10.77, 106.69), LatLng(10.771, 106.691), emptyList(), 120.0, 90),
                Leg.Ride(1, "1-0", 10, 20, 4, emptyList(), estimated = false),
                Leg.Walk(LatLng(10.78, 106.70), LatLng(10.781, 106.701), emptyList(), 80.0, 60),
                Leg.Ride(999, "999-0", 21, 30, 3, emptyList(), estimated = false)
            ),
            totalSeconds = 900,
            transferCount = 1,
            walkMeters = 200.0,
            fare = summarizeFares(listOf(FareStatus.Normal(7000), FareStatus.Normal(7000)))
        )

        assertEquals(listOf("08", "#999"), plan.routeNumbers(mapOf(1 to "08")))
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
