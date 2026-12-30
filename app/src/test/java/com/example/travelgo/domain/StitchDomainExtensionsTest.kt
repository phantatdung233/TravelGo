package com.example.travelgo.domain

import com.example.travelgo.domain.model.Headway
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.domain.model.OperatingHours
import com.example.travelgo.domain.model.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StitchDomainExtensionsTest {

    private fun route(
        id: Int,
        routeNo: String,
        type: String = "Phổ thông - Có trợ giá",
        operator: String = "HTX 19/5",
        fareVnd: Int = 6000
    ) = Route(
        id = id,
        routeNo = routeNo,
        name = "Tuyến $routeNo",
        type = type,
        operator = operator,
        fareVnd = fareVnd,
        headway = Headway(10, 15),
        operatingHours = OperatingHours(300, 1230),
        timeOfTrip = "40",
        totalTrip = "100",
        timetableIn = "",
        timetableOut = "",
        directionIds = listOf("R$id:0", "R$id:1")
    )

    @Test
    fun routeFilterMatchesAllCategoriesAccurately() {
        val subsidized = route(1, "01", type = "Phổ thông - Có trợ giá")
        val vinBus = route(
            2,
            "D4",
            type = "Phổ thông - Có trợ giá",
            operator = "Công ty TNHH Vận tải sinh thái Vinbus, ĐT: 1900 866 663",
            fareVnd = 7000
        )
        val nonSubsidized = route(
            3,
            "109",
            type = "Phổ thông - Không trợ giá",
            fareVnd = 15000
        )
        val savedIds = setOf(2, 3)

        assertTrue(subsidized.matchesFilter(RouteFilter.ALL, savedIds))
        assertTrue(subsidized.matchesFilter(RouteFilter.SUBSIDIZED, savedIds))
        assertFalse(nonSubsidized.matchesFilter(RouteFilter.SUBSIDIZED, savedIds))

        assertTrue(nonSubsidized.matchesFilter(RouteFilter.NON_SUBSIDIZED, savedIds))
        assertFalse(subsidized.matchesFilter(RouteFilter.NON_SUBSIDIZED, savedIds))
        assertFalse(vinBus.matchesFilter(RouteFilter.NON_SUBSIDIZED, savedIds))

        assertTrue(vinBus.matchesFilter(RouteFilter.VINBUS, savedIds))
        assertFalse(subsidized.matchesFilter(RouteFilter.VINBUS, savedIds))
        assertFalse(nonSubsidized.matchesFilter(RouteFilter.VINBUS, savedIds))

        assertTrue(vinBus.matchesFilter(RouteFilter.SAVED, savedIds))
        assertTrue(nonSubsidized.matchesFilter(RouteFilter.SAVED, savedIds))
        assertFalse(subsidized.matchesFilter(RouteFilter.SAVED, savedIds))
    }

    @Test
    fun leastWalkingRankingSortsByWalkMetersThenDurationThenTransfers() {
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

        val fastButLongWalk = Plan(
            legs = listOf(walkLeg350, ride10km),
            totalSeconds = 1800,
            transferCount = 0,
            walkMeters = 350.0,
            fare = PlanFare(7000, listOf(7000))
        )
        val slowerButShortWalk = Plan(
            legs = listOf(walkLeg100, ride10km),
            totalSeconds = 2100,
            transferCount = 1,
            walkMeters = 100.0,
            fare = PlanFare(12000, listOf(6000, 6000))
        )

        val leastWalking = listOf(fastButLongWalk, slowerButShortWalk).rankedBy(RankingMode.LEAST_WALKING)
        assertEquals(listOf(slowerButShortWalk, fastButLongWalk), leastWalking)
        assertEquals(10_350.0, fastButLongWalk.totalDistanceMeters, 1e-6)
        assertEquals("10,4 km", formatPlanDistance(fastButLongWalk.totalDistanceMeters))
        assertEquals("450 m", formatPlanDistance(450.0))
    }

    @Test
    fun normalizeFavoriteLabelAcceptsBothShortAndFullWorkLabel() {
        assertEquals(WORK_LABEL, normalizeFavoriteLabel("Nơi làm"))
        assertEquals(WORK_LABEL, normalizeFavoriteLabel("  nơi   làm "))
        assertEquals(WORK_LABEL, normalizeFavoriteLabel("Nơi làm việc"))
    }

    @Test
    fun compactFormattingAndDirectionLabelsMatchSpec() {
        assertEquals("6.000đ", formatFareCompact(6000))
        assertEquals("15.000đ", formatFareCompact(15000))

        assertEquals("12 phút/chuyến", formatHeadwayPerTrip(Headway(12, 12)))
        assertEquals("6-12 phút/chuyến", formatHeadwayPerTrip(Headway(6, 12)))

        assertEquals("Chiều đi", directionTabLabel(0))
        assertEquals("Chiều về", directionTabLabel(1))
    }

    @Test
    fun summarizeFareGuideAggregatesRealDatasetTiers() {
        val routes = listOf(
            route(1, "01", type = "Phổ thông - Có trợ giá", fareVnd = 5000),
            route(2, "19", type = "Phổ thông - Có trợ giá", fareVnd = 7000),
            route(3, "D4", type = "Phổ thông - Có trợ giá", operator = "Vinbus", fareVnd = 7000),
            route(4, "109", type = "Phổ thông - Không trợ giá", fareVnd = 15000)
        )

        val summary = summarizeFareGuide(routes)
        assertEquals(4, summary.totalRoutes)
        assertEquals(3, summary.subsidized.routeCount)
        assertEquals(5000, summary.subsidized.minFareVnd)
        assertEquals(7000, summary.subsidized.maxFareVnd)
        assertEquals(1, summary.nonSubsidized.routeCount)
        assertEquals(15000, summary.nonSubsidized.minFareVnd)
        assertEquals(1, summary.vinBus.routeCount)
    }

    @Test
    fun searchHistoryPairKeyDeduplicatesIdenticalEndpointsAndDistinguishesReversed() {
        val a = PlacePoint("Bến Thành", 10.77201, 106.69802, PlaceSource.Address)
        val aSame = PlacePoint("  bến thành ", 10.77204, 106.69801, PlaceSource.Station)
        val b = PlacePoint("ĐH Quốc Gia", 10.87001, 106.80302, PlaceSource.Address)

        assertEquals(buildSearchHistoryPairKey(a, b), buildSearchHistoryPairKey(aSame, b))
        assertNotEquals(buildSearchHistoryPairKey(a, b), buildSearchHistoryPairKey(b, a))
    }
}
