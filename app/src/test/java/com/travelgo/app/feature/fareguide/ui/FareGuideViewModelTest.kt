package com.travelgo.app.feature.fareguide.ui

import android.app.Application
import android.os.Looper
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.DatasetCounts
import com.travelgo.app.core.model.DatasetManifest
import com.travelgo.app.core.model.Headway
import com.travelgo.app.core.model.OperatingHours
import com.travelgo.app.core.model.Route
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class FareGuideViewModelTest {

    private fun sampleBaseline(): BaselineData {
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
        return BaselineData(
            manifest = DatasetManifest(
                version = "1.0.0",
                releasedAt = "2026-11-29",
                sizeBytes = 3_932_160L,
                files = emptyMap(),
                counts = DatasetCounts(3, 0, 0, 0)
            ),
            stops = emptyList(),
            directions = emptyList(),
            routes = listOf(r1, r2, r3)
        )
    }

    @Test
    fun handlesErrorEmptyAndSuccessStates() {
        val failModel = FareGuideViewModel(object : DataRepository {
            override suspend fun loadBaseline(): BaselineData = error("load failed")
        })
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(FareGuideUiState.Error, failModel.state.value)

        val emptyModel = FareGuideViewModel(object : DataRepository {
            override suspend fun loadBaseline(): BaselineData =
                sampleBaseline().copy(routes = emptyList())
        })
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(FareGuideUiState.Empty, emptyModel.state.value)

        val okModel = FareGuideViewModel(object : DataRepository {
            override suspend fun loadBaseline(): BaselineData = sampleBaseline()
        })
        shadowOf(Looper.getMainLooper()).idle()
        val ok = okModel.state.value as FareGuideUiState.Success
        assertEquals(3, ok.summary.totalRoutes)
        assertEquals(2, ok.summary.subsidized.routeCount)
        assertEquals(1, ok.summary.nonSubsidized.routeCount)
        assertEquals(1, ok.summary.vinBus.routeCount)
    }
}
