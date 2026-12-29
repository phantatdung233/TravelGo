package com.example.travelgo.domain

import com.example.travelgo.domain.model.FareStatus
import com.example.travelgo.domain.model.Headway
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.domain.model.OperatingHours
import com.example.travelgo.domain.model.Route
import com.example.travelgo.domain.model.RouteGroup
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
        group: RouteGroup = RouteGroup.REGULAR,
        operator: String = "HTX 19/5",
        fare: FareStatus = FareStatus.Normal(6000)
    ) = Route(
        id = id,
        routeNo = routeNo,
        name = "Tuyến $routeNo",
        type = type,
        group = group,
        operator = operator,
        fare = fare,
        headway = Headway.Minutes(10, 15),
        operatingHours = OperatingHours.Minutes(300, 1230),
        timeOfTrip = "40",
        totalTrip = "100",
        timetableIn = "",
        timetableOut = "",
        directionIds = listOf("R$id:0")
    )

    @Test
    fun routeFilterMatchesAllCategoriesAccurately() {
        val subsidized = route(1, "01", type = "Phổ thông - Có trợ giá")
        val vinBus = route(
            2,
            "D4",
            type = "Phổ thông - Có trợ giá",
            operator = "Công ty TNHH Vận tải sinh thái Vinbus, ĐT: 1900 866 663",
            fare = FareStatus.Normal(7000)
        )
        val nonSubsidized = route(
            3,
            "109",
            type = "Phổ thông - Không trợ giá",
            fare = FareStatus.Normal(15000)
        )
        val special = route(
            4,
            "DL01",
            type = "Không trợ giá - Du lịch",
            group = RouteGroup.SPECIAL,
            fare = FareStatus.FareConflict(330000, "330000 VND")
        )
        val savedIds = setOf(2, 4)

        assertTrue(subsidized.matchesFilter(RouteFilter.ALL, savedIds))
        assertTrue(subsidized.matchesFilter(RouteFilter.SUBSIDIZED, savedIds))
        assertFalse(nonSubsidized.matchesFilter(RouteFilter.SUBSIDIZED, savedIds))
        assertFalse(special.matchesFilter(RouteFilter.SUBSIDIZED, savedIds))

        assertTrue(vinBus.matchesFilter(RouteFilter.VINBUS, savedIds))
        assertFalse(subsidized.matchesFilter(RouteFilter.VINBUS, savedIds))

        assertTrue(special.matchesFilter(RouteFilter.SPECIAL, savedIds))
        assertFalse(nonSubsidized.matchesFilter(RouteFilter.SPECIAL, savedIds))

        assertTrue(vinBus.matchesFilter(RouteFilter.SAVED, savedIds))
        assertTrue(special.matchesFilter(RouteFilter.SAVED, savedIds))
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
            estimated = false,
            distanceMeters = 10_000.0
        )

        val fastButLongWalk = Plan(
            legs = listOf(walkLeg350, ride10km),
            totalSeconds = 1800,
            transferCount = 0,
            walkMeters = 350.0,
            fare = PlanFare(7000, hasConflict = false, hasMissing = false, legFares = listOf(FareStatus.Normal(7000)))
        )
        val slowerButShortWalk = Plan(
            legs = listOf(walkLeg100, ride10km),
            totalSeconds = 2100,
            transferCount = 1,
            walkMeters = 100.0,
            fare = PlanFare(12000, hasConflict = false, hasMissing = false, legFares = listOf(FareStatus.Normal(6000), FareStatus.Normal(6000)))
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
        assertEquals("6.000đ", formatFareCompact(FareStatus.Normal(6000)))
        assertEquals("6.000đ*", formatFareCompact(FareStatus.FareConflict(6000, "6000 / 7000")))
        assertEquals("Chưa rõ giá", formatFareCompact(FareStatus.FareMissing))

        assertEquals("12 phút/chuyến", formatHeadwayPerTrip(Headway.Minutes(12, 12)))
        assertEquals("6-12 phút/chuyến", formatHeadwayPerTrip(Headway.Minutes(6, 12)))
        assertEquals("Chưa có giãn cách", formatHeadwayPerTrip(null))

        assertEquals("Chiều đi", directionTabLabel(0, 2, "Chợ Lớn"))
        assertEquals("Chiều về", directionTabLabel(1, 2, "Bến Thành"))
        assertEquals("Chiều đi: Sân bay TSN", directionTabLabel(0, 1, "Sân bay TSN"))
    }

    @Test
    fun summarizeFareGuideAggregatesRealDatasetTiers() {
        val routes = listOf(
            route(1, "01", type = "Phổ thông - Có trợ giá", fare = FareStatus.Normal(5000)),
            route(2, "19", type = "Phổ thông - Có trợ giá", fare = FareStatus.Normal(7000)),
            route(3, "D4", type = "Phổ thông - Có trợ giá", operator = "Vinbus", fare = FareStatus.Normal(7000)),
            route(4, "109", type = "Phổ thông - Không trợ giá", fare = FareStatus.Normal(15000)),
            route(5, "DL01", type = "Du lịch", group = RouteGroup.SPECIAL, fare = FareStatus.Normal(150000))
        )

        val summary = summarizeFareGuide(routes)
        assertEquals(5, summary.totalRoutes)
        assertEquals(3, summary.subsidized.routeCount)
        assertEquals(5000, summary.subsidized.minFareVnd)
        assertEquals(7000, summary.subsidized.maxFareVnd)
        assertEquals(1, summary.nonSubsidizedRegular.routeCount)
        assertEquals(15000, summary.nonSubsidizedRegular.minFareVnd)
        assertEquals(1, summary.vinBus.routeCount)
        assertEquals(1, summary.special.routeCount)
        assertEquals(150000, summary.special.maxFareVnd)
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
