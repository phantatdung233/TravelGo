package com.example.travelgo.ui.more

import android.os.Looper
import com.example.travelgo.domain.DataRepository
import com.example.travelgo.domain.FavoriteRoutesRepository
import com.example.travelgo.domain.PlacePoint
import com.example.travelgo.domain.PlaceSource
import com.example.travelgo.domain.RouteFilter
import com.example.travelgo.domain.SearchHistoryEntry
import com.example.travelgo.domain.SearchHistoryRepository
import com.example.travelgo.domain.ThemeMode
import com.example.travelgo.domain.ThemePreferenceRepository
import com.example.travelgo.domain.model.BaselineData
import com.example.travelgo.domain.model.DatasetCounts
import com.example.travelgo.domain.model.DatasetManifest
import com.example.travelgo.domain.model.Headway
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.domain.model.OperatingHours
import com.example.travelgo.domain.model.Route
import com.example.travelgo.domain.model.RouteDirection
import com.example.travelgo.domain.model.ShapeSegment
import com.example.travelgo.domain.model.Stop
import com.example.travelgo.domain.model.StopVisit
import com.example.travelgo.ui.favorites.FakeFavoritesRepository
import com.example.travelgo.ui.favorites.FavoritesViewModel
import com.example.travelgo.ui.home.HomeViewModel
import com.example.travelgo.ui.routes.RouteDetailState
import com.example.travelgo.ui.routes.RouteDetailViewModel
import com.example.travelgo.ui.routes.RoutesViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

class FakeFavoriteRoutesRepository(initial: Set<Int> = emptySet()) : FavoriteRoutesRepository {
    private val saved = MutableStateFlow(initial)

    override fun observeSavedRouteIds(): Flow<Set<Int>> = saved

    override suspend fun toggle(routeId: Int): Boolean {
        val next = saved.value.toMutableSet()
        val added = if (routeId in next) {
            next.remove(routeId)
            false
        } else {
            next.add(routeId)
            true
        }
        saved.value = next
        return added
    }

    override suspend fun isSaved(routeId: Int): Boolean = routeId in saved.value
}

class FakeSearchHistoryRepository(
    initial: List<SearchHistoryEntry> = emptyList(),
    var failObserve: Boolean = false
) : SearchHistoryRepository {
    private val items = MutableStateFlow(initial)
    private var nextId = (initial.maxOfOrNull { it.id } ?: 0L) + 1L

    override fun observeRecent(): Flow<List<SearchHistoryEntry>> =
        if (failObserve) flow { error("history failure") } else items

    override suspend fun record(origin: PlacePoint, destination: PlacePoint) {
        val entry = SearchHistoryEntry(
            id = nextId++,
            originName = origin.name,
            originLat = origin.lat,
            originLng = origin.lng,
            destinationName = destination.name,
            destinationLat = destination.lat,
            destinationLng = destination.lng,
            searchedAtMillis = nextId * 1000L
        )
        items.value = listOf(entry) + items.value
    }

    override suspend fun delete(id: Long) {
        items.value = items.value.filterNot { it.id == id }
    }

    override suspend fun clearAll() {
        items.value = emptyList()
    }
}

class FakeThemePreferenceRepository(initial: ThemeMode = ThemeMode.SYSTEM) : ThemePreferenceRepository {
    private val flow = MutableStateFlow(initial)
    override fun observeThemeMode(): Flow<ThemeMode> = flow
    override suspend fun setThemeMode(mode: ThemeMode) {
        flow.value = mode
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StitchViewModelsTest {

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

    private fun fakeDataRepo(data: BaselineData = sampleBaseline(), fail: Boolean = false): DataRepository =
        object : DataRepository {
            override suspend fun loadBaseline(): BaselineData {
                if (fail) error("load failed")
                return data
            }
        }

    @Test
    fun routesViewModelFiltersByCategorySavedAndQuery() {
        val savedRepo = FakeFavoriteRoutesRepository(setOf(2))
        val model = RoutesViewModel(fakeDataRepo(), savedRepo, kotlinx.coroutines.Dispatchers.Unconfined)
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

        model.clearFilters()
        assertEquals(RouteFilter.ALL, model.state.value.filter)
        assertEquals(3, model.state.value.rows.size)
    }

    @Test
    fun routeDetailViewModelTogglesSavedState() {
        val savedRepo = FakeFavoriteRoutesRepository()
        val model = RouteDetailViewModel(fakeDataRepo(), routeId = 1, favoriteRoutesRepository = savedRepo)
        shadowOf(Looper.getMainLooper()).idle()

        val initial = model.state.value as RouteDetailState.Ready
        assertFalse(initial.isSaved)

        model.toggleSaved()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue((model.state.value as RouteDetailState.Ready).isSaved)
    }

    @Test
    fun homeViewModelComputesNearestStopWithRouteNumbers() {
        val model = HomeViewModel(
            favoritesRepository = FakeFavoritesRepository(),
            dataRepository = fakeDataRepo(),
            debounceMillis = 0L,
            searchDispatcher = Dispatchers.Unconfined
        )
        shadowOf(Looper.getMainLooper()).idle()

        model.updateLocation(LatLng(10.7721, 106.6981))
        shadowOf(Looper.getMainLooper()).idle()

        val nearest = model.state.value.nearestStop
        assertNotNull(nearest)
        assertEquals(1, nearest!!.stationId)
        assertEquals("Bến Thành", nearest.name)
        assertEquals(listOf("01", "109", "D4"), nearest.routeNumbers)
    }

    @Test
    fun favoritesViewModelExposesSavedRoutesSummary() {
        val savedRepo = FakeFavoriteRoutesRepository(setOf(1, 3))
        val model = FavoritesViewModel(
            repository = FakeFavoritesRepository(),
            favoriteRoutesRepository = savedRepo,
            dataRepository = fakeDataRepo()
        )
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(listOf("01", "109"), model.state.value.savedRoutes.map { it.routeNo })
        model.toggleSavedRoute(1)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf("109"), model.state.value.savedRoutes.map { it.routeNo })
    }

    @Test
    fun themeSearchHistoryAndFareGuideViewModelsHandleAllStates() {
        val themeRepo = FakeThemePreferenceRepository()
        val themeModel = ThemeViewModel(themeRepo)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(ThemeMode.SYSTEM, themeModel.themeMode.value)
        themeModel.setThemeMode(ThemeMode.DARK)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(ThemeMode.DARK, themeModel.themeMode.value)

        val historyRepo = FakeSearchHistoryRepository(failObserve = true)
        val historyModel = SearchHistoryViewModel(historyRepo)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(historyModel.state.value is SearchHistoryUiState.Error)

        historyRepo.failObserve = false
        historyModel.retry()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(SearchHistoryUiState.Empty, historyModel.state.value)

        val fareFailModel = FareGuideViewModel(fakeDataRepo(fail = true))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(FareGuideUiState.Error, fareFailModel.state.value)

        val fareOkModel = FareGuideViewModel(fakeDataRepo())
        shadowOf(Looper.getMainLooper()).idle()
        val ok = fareOkModel.state.value as FareGuideUiState.Success
        assertEquals(3, ok.summary.totalRoutes)
        assertEquals(2, ok.summary.subsidized.routeCount)
    }
}
