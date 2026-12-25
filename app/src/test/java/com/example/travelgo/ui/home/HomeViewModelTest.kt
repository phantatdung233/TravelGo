package com.example.travelgo.ui.home

import android.os.Looper
import com.example.travelgo.domain.DataRepository
import com.example.travelgo.domain.FavoritePlace
import com.example.travelgo.domain.HOME_LABEL
import com.example.travelgo.domain.WORK_LABEL
import com.example.travelgo.domain.model.BaselineData
import com.example.travelgo.domain.model.DatasetCounts
import com.example.travelgo.domain.model.DatasetManifest
import com.example.travelgo.domain.model.FareStatus
import com.example.travelgo.domain.model.Headway
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.domain.model.OperatingHours
import com.example.travelgo.domain.model.Route
import com.example.travelgo.domain.model.RouteDirection
import com.example.travelgo.domain.model.RouteGroup
import com.example.travelgo.domain.model.ShapeSegment
import com.example.travelgo.domain.model.Stop
import com.example.travelgo.domain.model.StopVisit
import com.example.travelgo.ui.favorites.FakeFavoritesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeViewModelTest {
    private fun fakeBaselineData(): BaselineData {
        val stopA = Stop(1, "Bến Thành", "Quận 1", LatLng(10.772, 106.698), "ben thanh quan 1")
        val stopB = Stop(2, "Suối Tiên", "Thủ Đức", LatLng(10.866, 106.803), "suoi tien thu duc")
        val dir = RouteDirection(
            id = "R60:0",
            routeId = 60,
            direction = 0,
            name = "Bến Thành → Suối Tiên",
            visits = listOf(
                StopVisit(1, 1, ShapeSegment(emptyList(), 0.0), false, null),
                StopVisit(2, 2, ShapeSegment(emptyList(), 0.0), false, null)
            )
        )
        val route60 = Route(
            id = 60,
            routeNo = "60-1",
            name = "Bến Thành - Suối Tiên",
            type = "Phổ thông",
            group = RouteGroup.REGULAR,
            operator = "Test",
            fare = FareStatus.Normal(7000),
            headway = Headway.Minutes(10, 15),
            operatingHours = OperatingHours.Minutes(300, 1200),
            timeOfTrip = "60",
            totalTrip = "100",
            timetableIn = "",
            timetableOut = "",
            directionIds = listOf("R60:0")
        )
        return BaselineData(
            manifest = DatasetManifest("1.0.0", "2026-11-29", 0, emptyMap(), DatasetCounts(1, 1, 2, 2)),
            stops = listOf(stopA, stopB),
            directions = listOf(dir),
            routes = listOf(route60)
        )
    }

    private fun fakeDataRepo(data: BaselineData = fakeBaselineData()) = object : DataRepository {
        override suspend fun loadBaseline(): BaselineData = data
    }

    private fun idleMain(advanceMs: Long = 0L) {
        if (advanceMs > 0L) {
            shadowOf(Looper.getMainLooper()).idleFor(advanceMs, TimeUnit.MILLISECONDS)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test fun usesDefaultCenterWithoutLocation() {
        val model = HomeViewModel()
        assertTrue(model.state.value.initializing)
        model.updateLocation(null)
        assertFalse(model.state.value.initializing)
        assertEquals(LatLng(10.7769, 106.7009), model.state.value.previewCenter)
    }

    @Test fun usesDeviceLocationAndFallsBackWhenItBecomesUnavailable() {
        val model = HomeViewModel()
        val location = LatLng(10.8, 106.7)
        model.updateLocation(location)
        assertEquals(location, model.state.value.previewCenter)
        model.updateLocation(null)
        assertEquals(LatLng(10.7769, 106.7009), model.state.value.previewCenter)
    }

    @Test fun observesCommutePairAndHidesWhenHomeIsDeleted() = runBlocking {
        val repo = FakeFavoritesRepository(
            listOf(
                FavoritePlace(1, "Nhà tôi", HOME_LABEL, null, 10.7, 106.6, 1),
                FavoritePlace(2, "Công ty", WORK_LABEL, null, 10.8, 106.7, 2)
            )
        )
        val model = HomeViewModel(repo)
        idleMain()

        assertNotNull(model.state.value.commutePair)
        assertEquals(1L, model.state.value.commutePair?.first?.id)
        assertEquals(2L, model.state.value.commutePair?.second?.id)

        repo.delete(1L)
        idleMain()
        assertNull(model.state.value.commutePair)
    }

    @Test fun searchTransitionsThroughShortLoadingEmptyAndSuccessStates() {
        val favRepo = FakeFavoritesRepository(
            listOf(FavoritePlace(1, "Quán Bến Thành", "Yêu thích", null, 10.77, 106.69, 1))
        )
        val model = HomeViewModel(
            favoritesRepository = favRepo,
            dataRepository = fakeDataRepo(),
            debounceMillis = 100L,
            searchDispatcher = Dispatchers.Unconfined
        )
        idleMain()

        model.updateSearchQuery("   ")
        assertEquals(UnifiedSearchUiState.Idle, model.state.value.searchState)

        model.updateSearchQuery("b")
        assertEquals(UnifiedSearchUiState.ShortQuery("b"), model.state.value.searchState)

        model.updateSearchQuery("ben thanh")
        assertTrue(model.state.value.searchState is UnifiedSearchUiState.Loading)

        idleMain(150L)
        val success = model.state.value.searchState as UnifiedSearchUiState.Success
        assertEquals("ben thanh", success.query)
        assertEquals(listOf(60), success.results.routes.map { it.routeId })
        assertEquals(listOf(1), success.results.stops.map { it.stationId })
        assertEquals(listOf(1L), success.results.favorites.map { it.placeId })

        model.updateSearchQuery("khong co ket qua")
        idleMain(150L)
        assertEquals(UnifiedSearchUiState.Empty("khong co ket qua"), model.state.value.searchState)
    }

    @Test fun clearingQueryCancelsPendingSearchAndPreventsStaleResult() {
        val model = HomeViewModel(
            dataRepository = fakeDataRepo(),
            debounceMillis = 200L,
            searchDispatcher = Dispatchers.Unconfined
        )
        idleMain()

        model.updateSearchQuery("ben thanh")
        assertTrue(model.state.value.searchState is UnifiedSearchUiState.Loading)

        model.clearSearch()
        assertEquals(UnifiedSearchUiState.Idle, model.state.value.searchState)
        assertEquals("", model.state.value.searchQuery)

        idleMain(300L)
        assertEquals(UnifiedSearchUiState.Idle, model.state.value.searchState)
    }

    @Test fun rapidQueryChangesKeepOnlyLatestResults() {
        val model = HomeViewModel(
            dataRepository = fakeDataRepo(),
            debounceMillis = 200L,
            searchDispatcher = Dispatchers.Unconfined
        )
        idleMain()

        model.updateSearchQuery("ben thanh")
        idleMain(100L)
        model.updateSearchQuery("suoi tien")
        idleMain(120L)
        // Old query would have completed at 200ms, new one is still debouncing until 300ms.
        assertTrue(model.state.value.searchState is UnifiedSearchUiState.Loading)

        idleMain(150L)
        val success = model.state.value.searchState as UnifiedSearchUiState.Success
        assertEquals("suoi tien", success.query)
        assertEquals(listOf(2), success.results.stops.map { it.stationId })
    }

    @Test fun baselineLoadFailureYieldsErrorStateAndAllowsRetry() {
        var shouldFail = true
        val flakyRepo = object : DataRepository {
            override suspend fun loadBaseline(): BaselineData {
                if (shouldFail) error("IO failure")
                return fakeBaselineData()
            }
        }
        val model = HomeViewModel(
            dataRepository = flakyRepo,
            debounceMillis = 50L,
            searchDispatcher = Dispatchers.Unconfined
        )
        idleMain()
        assertTrue(model.state.value.baselineError)

        model.updateSearchQuery("ben thanh")
        idleMain(100L)
        assertEquals(UnifiedSearchUiState.Error("ben thanh"), model.state.value.searchState)

        shouldFail = false
        model.retryBaselineLoad()
        idleMain()
        assertFalse(model.state.value.baselineError)
        val success = model.state.value.searchState as UnifiedSearchUiState.Success
        assertEquals(listOf(1), success.results.stops.map { it.stationId })
    }
}
