package com.travelgo.app.feature.routes.ui

import android.app.Application
import android.os.Looper
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.DatasetCounts
import com.travelgo.app.core.model.DatasetManifest
import com.travelgo.app.core.model.Headway
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.OperatingHours
import com.travelgo.app.core.model.Route
import com.travelgo.app.core.model.RouteDirection
import com.travelgo.app.core.model.ShapeSegment
import com.travelgo.app.core.model.Stop
import com.travelgo.app.core.model.StopVisit
import com.travelgo.app.feature.routes.domain.RouteFilter
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RoutesViewModelTest {

    private fun sampleBaseline(): BaselineData {
        val s1 = Stop(1, "Bến Thành", "Q1", LatLng(10.7720, 106.6980), "ben thanh")
        val s2 = Stop(2, "Chợ Lớn", "Q5", LatLng(10.7510, 106.6530), "cho lon")
        val r1 = Route(
            id = 1,
            routeNo = "01",
            name = "Bến Thành - Chợ Lớn",
            type = "Phổ thông - Có trợ giá",
            operator = "Bảo Yến",
            fareVnd = 6000,
            headway = Headway(10, 15),
            operatingHours = OperatingHours(300, 1230),
            timeOfTrip = "35",
            totalTrip = "80",
            timetableIn = "",
            timetableOut = "",
            directionIds = listOf("R1:0")
        )
        val r2 = Route(
            id = 2,
            routeNo = "D4",
            name = "Vinhomes GP - BX Sài Gòn",
            type = "Phổ thông - Có trợ giá",
            operator = "Công ty TNHH Vận tải sinh thái Vinbus",
            fareVnd = 7000,
            headway = Headway(15, 20),
            operatingHours = OperatingHours(300, 1320),
            timeOfTrip = "55",
            totalTrip = "90",
            timetableIn = "",
            timetableOut = "",
            directionIds = listOf("R2:0")
        )
        val r3 = Route(
            id = 3,
            routeNo = "109",
            name = "BX Sài Gòn - Sân bay",
            type = "Phổ thông - Không trợ giá",
            operator = "Phương Trang",
            fareVnd = 15000,
            headway = Headway(15, 20),
            operatingHours = OperatingHours(360, 1320),
            timeOfTrip = "45",
            totalTrip = "30",
            timetableIn = "",
            timetableOut = "",
            directionIds = listOf("R3:0")
        )
        val visits = listOf(
            StopVisit(1, 0, ShapeSegment(emptyList(), 0.0)),
            StopVisit(2, 1, ShapeSegment(listOf(s1.location, s2.location), 4000.0))
        )
        return BaselineData(
            manifest = DatasetManifest(
                version = "1.0.0",
                releasedAt = "2026-11-29",
                sizeBytes = 3_932_160L,
                files = emptyMap(),
                counts = DatasetCounts(3, 3, 2, 6)
            ),
            stops = listOf(s1, s2),
            directions = listOf(
                RouteDirection("R1:0", 1, 0, "Chiều đi", visits),
                RouteDirection("R2:0", 2, 0, "Chiều đi", visits),
                RouteDirection("R3:0", 3, 0, "Chiều đi", visits)
            ),
            routes = listOf(r1, r2, r3)
        )
    }

    private fun fakeDataRepo(data: BaselineData = sampleBaseline()): DataRepository =
        object : DataRepository {
            override suspend fun loadBaseline(): BaselineData = data
        }

    @Test
    fun routesViewModelFiltersByCategorySavedAndQuery() {
        val savedRepo = FakeFavoriteRoutesRepository(setOf(2))
        val model = RoutesViewModel(fakeDataRepo(), savedRepo, Dispatchers.Unconfined)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(3, model.state.value.totalCount)
        assertEquals(3, model.state.value.rows.size)
        assertEquals(
            mapOf(
                RouteFilter.ALL to 3,
                RouteFilter.SUBSIDIZED to 2,
                RouteFilter.NON_SUBSIDIZED to 1,
                RouteFilter.VINBUS to 1,
                RouteFilter.SAVED to 1
            ),
            model.state.value.filterCounts
        )
        assertTrue(model.state.value.rows.first { it.number == "D4" }.isVinBus)
        assertFalse(model.state.value.rows.first { it.number == "01" }.isVinBus)

        model.setFilter(RouteFilter.VINBUS)
        assertEquals(listOf("D4"), model.state.value.rows.map { it.number })

        model.setFilter(RouteFilter.SUBSIDIZED)
        assertEquals(listOf("01", "D4"), model.state.value.rows.map { it.number })

        model.setFilter(RouteFilter.NON_SUBSIDIZED)
        assertEquals(listOf("109"), model.state.value.rows.map { it.number })

        model.setFilter(RouteFilter.SAVED)
        assertEquals(listOf("D4"), model.state.value.rows.map { it.number })

        model.toggleSaved(1)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf("01", "D4"), model.state.value.rows.map { it.number })
        assertEquals(2, model.state.value.filterCounts[RouteFilter.SAVED])

        model.setQuery("vin")
        assertEquals(listOf("D4"), model.state.value.rows.map { it.number })

        model.clearFilters()
        assertEquals(RouteFilter.ALL, model.state.value.filter)
        assertEquals("", model.state.value.query)
        assertEquals(3, model.state.value.rows.size)
    }
}
