package com.travelgo.app.feature.home.ui

import android.app.Application
import android.os.Looper
import com.travelgo.app.acceptance.readTestBaselineResource
import com.travelgo.app.core.baseline.AssetDataRepository
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.FavoriteRoutesRepository
import com.travelgo.app.core.domain.FavoriteStopsRepository
import com.travelgo.app.core.domain.GeocodingProvider
import com.travelgo.app.core.domain.SearchHistoryRepository
import com.travelgo.app.core.model.AddressSearchState
import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.DatasetCounts
import com.travelgo.app.core.model.DatasetManifest
import com.travelgo.app.core.model.GeocodePlace
import com.travelgo.app.core.model.GeocodeResult
import com.travelgo.app.core.model.Headway
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.OperatingHours
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.Route
import com.travelgo.app.core.model.RouteDirection
import com.travelgo.app.core.model.SearchHistoryEntry
import com.travelgo.app.core.model.ShapeSegment
import com.travelgo.app.core.model.Stop
import com.travelgo.app.core.model.StopVisit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

private class FakeHomeSearchHistoryRepository(
    initial: List<SearchHistoryEntry> = emptyList()
) : SearchHistoryRepository {
    private val items = MutableStateFlow(initial)
    override fun observeRecent(): Flow<List<SearchHistoryEntry>> = items
    override suspend fun record(origin: PlacePoint, destination: PlacePoint) = Unit
    override suspend fun delete(id: Long) {
        items.value = items.value.filterNot { it.id == id }
    }
    override suspend fun clearAll() {
        items.value = emptyList()
    }
}

private class FakeHomeFavoriteStopsRepository(
    initial: Set<Int> = emptySet()
) : FavoriteStopsRepository {
    private val ids = MutableStateFlow(initial)
    override fun observeSavedStopIds(): Flow<Set<Int>> = ids
    override suspend fun toggle(stationId: Int): Boolean {
        val next = if (stationId in ids.value) ids.value - stationId else ids.value + stationId
        ids.value = next
        return stationId in next
    }
    override suspend fun isSaved(stationId: Int): Boolean = stationId in ids.value
}

private class FakeHomeFavoriteRoutesRepository(
    initial: Set<Int> = emptySet()
) : FavoriteRoutesRepository {
    private val ids = MutableStateFlow(initial)
    override fun observeSavedRouteIds(): Flow<Set<Int>> = ids
    override suspend fun toggle(routeId: Int): Boolean {
        val next = if (routeId in ids.value) ids.value - routeId else ids.value + routeId
        ids.value = next
        return routeId in next
    }
    override suspend fun isSaved(routeId: Int): Boolean = routeId in ids.value
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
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
                StopVisit(1, 1, ShapeSegment(emptyList(), 0.0)),
                StopVisit(2, 2, ShapeSegment(listOf(stopA.location, stopB.location), 1000.0))
            )
        )
        val route60 = Route(
            id = 60,
            routeNo = "60-1",
            name = "Bến Thành - Suối Tiên",
            type = "Phổ thông - Có trợ giá",
            operator = "Test",
            fareVnd = 7000,
            headway = Headway(10, 15),
            operatingHours = OperatingHours(300, 1200),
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

    @Test fun observesRecentSearchesSavedStopsAndSavedRoutes() = runBlocking {
        val historyRepo = FakeHomeSearchHistoryRepository(
            listOf(
                SearchHistoryEntry(1L, "Bến Thành", 10.772, 106.698, "Suối Tiên", 10.866, 106.803, 100L)
            )
        )
        val stopsRepo = FakeHomeFavoriteStopsRepository(linkedSetOf(1))
        val routesRepo = FakeHomeFavoriteRoutesRepository(linkedSetOf(60))
        val model = HomeViewModel(
            dataRepository = fakeDataRepo(),
            searchHistoryRepository = historyRepo,
            favoriteStopsRepository = stopsRepo,
            favoriteRoutesRepository = routesRepo,
            debounceMillis = 0L,
            searchDispatcher = Dispatchers.Unconfined
        )
        idleMain()

        assertTrue(model.state.value.hasRecentItems)
        assertEquals(listOf(1L), model.state.value.recentSearches.map { it.id })
        assertEquals(listOf(1), model.state.value.savedStops.map { it.stationId })
        assertEquals(listOf(60), model.state.value.savedRoutes.map { it.routeId })

        stopsRepo.toggle(1)
        routesRepo.toggle(60)
        historyRepo.clearAll()
        idleMain()
        assertFalse(model.state.value.hasRecentItems)
    }

    @Test fun searchTransitionsThroughShortLoadingEmptyAndSuccessStates() {
        val stopsRepo = FakeHomeFavoriteStopsRepository(setOf(1))
        val model = HomeViewModel(
            dataRepository = fakeDataRepo(),
            favoriteStopsRepository = stopsRepo,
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

    @Test fun homeViewModelComputesNearestStopWithRouteNumbers() {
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
        val multiRouteBaseline = BaselineData(
            manifest = DatasetManifest("1.0.0", "2026-11-29", 3_932_160L, emptyMap(), DatasetCounts(3, 3, 2, 6)),
            stops = listOf(s1, s2),
            directions = listOf(
                RouteDirection("R1:0", 1, 0, "Chiều đi", visits),
                RouteDirection("R2:0", 2, 0, "Chiều đi", visits),
                RouteDirection("R3:0", 3, 0, "Chiều đi", visits)
            ),
            routes = listOf(r1, r2, r3)
        )
        val model = HomeViewModel(
            dataRepository = fakeDataRepo(multiRouteBaseline),
            debounceMillis = 0L,
            searchDispatcher = Dispatchers.Unconfined
        )
        idleMain()

        model.updateLocation(LatLng(10.7721, 106.6981))
        idleMain()

        val nearest = model.state.value.nearestStop
        assertNotNull(nearest)
        assertEquals(1, nearest!!.stationId)
        assertEquals("Bến Thành", nearest.name)
        assertEquals(listOf("01", "109", "D4"), nearest.routeNumbers)
    }

    @Test fun togglingFavoritesOnRealBaselineIsFastWithoutRebuildingFullSearchIndex() = runBlocking {
        val realData = AssetDataRepository(::readTestBaselineResource).loadBaseline()
        val stopsRepo = FakeHomeFavoriteStopsRepository()
        val routesRepo = FakeHomeFavoriteRoutesRepository()
        val model = HomeViewModel(
            dataRepository = fakeDataRepo(realData),
            favoriteStopsRepository = stopsRepo,
            favoriteRoutesRepository = routesRepo,
            debounceMillis = 0L,
            searchDispatcher = Dispatchers.Unconfined
        )
        idleMain()
        // Warm up once
        routesRepo.toggle(realData.routes.first().id)
        idleMain()

        val startNs = System.nanoTime()
        repeat(5) { idx ->
            routesRepo.toggle(realData.routes[idx].id)
            stopsRepo.toggle(realData.stops[idx].id)
            idleMain()
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        println("PERF_HOME_FAVORITE_TOGGLE_10X_MS=$elapsedMs")
        assertTrue(
            "Expected 10 favorite toggles on real 4,279-stop baseline to stay under 50ms on main thread, took ${elapsedMs}ms",
            elapsedMs < 50.0
        )
    }

    @Test fun typingAutoSearchesAddressesAfterDebounceAndCancelsStaleQueries() {
        val queries = mutableListOf<String>()
        val samplePlace = GeocodePlace(
            shortName = "Landmark 81",
            fullAddress = "Landmark 81, Bình Thạnh, TP.HCM",
            secondaryAddress = "Bình Thạnh, TP.HCM",
            location = LatLng(10.7950, 106.7218),
            type = "building",
            outOfServiceArea = false
        )
        val fakeGeocode = object : GeocodingProvider {
            override suspend fun search(query: String, near: LatLng?): GeocodeResult {
                queries += query
                return if (query == "Landmark 81") {
                    GeocodeResult.Ok(listOf(samplePlace))
                } else {
                    GeocodeResult.Empty
                }
            }
        }
        val model = HomeViewModel(
            dataRepository = fakeDataRepo(),
            geocodingProvider = fakeGeocode,
            debounceMillis = 50L,
            addressDebounceMillis = 300L,
            searchDispatcher = Dispatchers.Unconfined,
            geocodeDispatcher = Dispatchers.Unconfined
        )
        idleMain()

        // Query < 3 chars không gọi geocode
        model.updateSearchQuery("La")
        idleMain(400L)
        assertEquals(emptyList<String>(), queries)
        assertEquals(AddressSearchState.Idle, model.state.value.addressSearchState)

        // Gõ nhanh liên tiếp: chỉ gọi geocode 1 lần cho từ khoá cuối cùng
        model.updateSearchQuery("Land")
        assertEquals(AddressSearchState.Loading, model.state.value.addressSearchState)
        idleMain(150L)
        model.updateSearchQuery("Landmark 81")
        idleMain(200L)
        assertEquals(emptyList<String>(), queries)

        idleMain(150L)
        assertEquals(listOf("Landmark 81"), queries)
        assertEquals(
            AddressSearchState.Success(listOf(samplePlace)),
            model.state.value.addressSearchState
        )

        // Xoá từ khoá đặt lại trạng thái địa chỉ về Idle
        model.clearSearch()
        assertEquals(AddressSearchState.Idle, model.state.value.addressSearchState)
    }
}
