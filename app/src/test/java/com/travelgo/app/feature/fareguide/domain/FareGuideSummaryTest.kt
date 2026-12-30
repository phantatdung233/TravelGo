package com.travelgo.app.feature.fareguide.domain

import com.travelgo.app.core.model.Headway
import com.travelgo.app.core.model.OperatingHours
import com.travelgo.app.core.model.Route
import org.junit.Assert.assertEquals
import org.junit.Test

class FareGuideSummaryTest {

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
    fun summarizeFareGuideAggregatesDatasetTiers() {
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
}
