package com.travelgo.app.feature.routes.domain

import com.travelgo.app.core.model.Headway
import com.travelgo.app.core.model.OperatingHours
import com.travelgo.app.core.model.Route
import com.travelgo.app.core.model.isSubsidized
import com.travelgo.app.core.model.isVinBus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteFilterTest {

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

        assertTrue(subsidized.isSubsidized())
        assertFalse(nonSubsidized.isSubsidized())
        assertTrue(vinBus.isVinBus())
        assertFalse(subsidized.isVinBus())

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
}
