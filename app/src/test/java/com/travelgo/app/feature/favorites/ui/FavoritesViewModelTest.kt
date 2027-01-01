package com.travelgo.app.feature.favorites.ui

import android.app.Application
import android.os.Looper
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.FavoriteRoutesRepository
import com.travelgo.app.core.domain.FavoriteStopsRepository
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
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

private class FakeFavoriteStopsRepo(
    initial: Set<Int> = emptySet(),
    var failObserve: Boolean = false
) : FavoriteStopsRepository {
    private val ids = MutableStateFlow(initial)
    override fun observeSavedStopIds(): Flow<Set<Int>> =
        if (failObserve) flow { error("DB failure") } else ids

    override suspend fun toggle(stationId: Int): Boolean {
        val next = if (stationId in ids.value) ids.value - stationId else LinkedHashSet<Int>().apply {
            add(stationId)
            addAll(ids.value)
        }
        ids.value = next
        return stationId in next
    }

    override suspend fun isSaved(stationId: Int): Boolean = stationId in ids.value
}

private class FakeFavoriteRoutesRepo(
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
class FavoritesViewModelTest {

    private fun sampleBaseline(): BaselineData {
        val s1 = Stop(35, "Bến xe buýt Sài Gòn", "Quận 1", LatLng(10.77, 106.69), "ben xe buyt sai gon")
        val s2 = Stop(10, "Chợ Bến Thành", "Quận 1", LatLng(10.772, 106.698), "cho ben thanh")
        val r1 = Route(1, "01", "Bến Thành - Chợ Lớn", "Có trợ giá", "Test", 5000, Headway(8, 12), OperatingHours(300, 1230), "35", listOf("R1:0"))
        val r19 = Route(19, "19", "Bến Thành - ĐH Quốc Gia", "Có trợ giá", "Test", 7000, Headway(10, 15), OperatingHours(300, 1260), "60", listOf("R19:0"))
        val visits = listOf(
            StopVisit(35, 0, ShapeSegment(emptyList(), 0.0)),
            StopVisit(10, 1, ShapeSegment(listOf(s1.location, s2.location), 500.0))
        )
        return BaselineData(
            manifest = DatasetManifest("1.0.0", "2026-11-29", 0, emptyMap(), DatasetCounts(2, 2, 2, 4)),
            stops = listOf(s1, s2),
            directions = listOf(
                RouteDirection("R1:0", 1, 0, "Chiều đi", visits),
                RouteDirection("R19:0", 19, 0, "Chiều đi", visits)
            ),
            routes = listOf(r19, r1)
        )
    }

    private fun dataRepo() = object : DataRepository {
        override suspend fun loadBaseline(): BaselineData = sampleBaseline()
    }

    @Test
    fun observesAndTogglesSavedStopsAndSavedRoutes() {
        val stopsRepo = FakeFavoriteStopsRepo(linkedSetOf(35, 10))
        val routesRepo = FakeFavoriteRoutesRepo(setOf(19, 1))
        val model = FavoritesViewModel(
            favoriteStopsRepository = stopsRepo,
            favoriteRoutesRepository = routesRepo,
            dataRepository = dataRepo(),
            computeDispatcher = Dispatchers.Unconfined
        )
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse(model.state.value.loading)
        assertNull(model.state.value.errorMessage)
        assertEquals(listOf(35, 10), model.state.value.savedStops.map { it.stationId })
        assertEquals(listOf("01", "19"), model.state.value.savedRoutes.map { it.routeNo })
        assertTrue(model.state.value.savedStops.first().routeNumbers.containsAll(listOf("01", "19")))

        model.toggleSavedStop(35)
        model.toggleSavedRoute(19)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(listOf(10), model.state.value.savedStops.map { it.stationId })
        assertEquals(listOf("01"), model.state.value.savedRoutes.map { it.routeNo })

        model.setQuery("ben thanh")
        assertEquals("ben thanh", model.state.value.query)
    }

    @Test
    fun filtersSavedStopsAndSavedRoutesByQueryInViewModel() {
        val stopsRepo = FakeFavoriteStopsRepo(linkedSetOf(35, 10))
        val routesRepo = FakeFavoriteRoutesRepo(setOf(19, 1))
        val model = FavoritesViewModel(
            favoriteStopsRepository = stopsRepo,
            favoriteRoutesRepository = routesRepo,
            dataRepository = dataRepo(),
            computeDispatcher = Dispatchers.Unconfined
        )
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(listOf(35, 10), model.state.value.filteredStops.map { it.stationId })
        assertEquals(listOf("01", "19"), model.state.value.filteredRoutes.map { it.routeNo })

        model.setQuery("cho ben")
        assertEquals(listOf(10), model.state.value.filteredStops.map { it.stationId })
        assertTrue(model.state.value.filteredRoutes.isEmpty())

        model.setQuery("19")
        assertEquals(listOf(35, 10), model.state.value.filteredStops.map { it.stationId })
        assertEquals(listOf("19"), model.state.value.filteredRoutes.map { it.routeNo })

        model.setQuery("quoc gia")
        assertTrue(model.state.value.filteredStops.isEmpty())
        assertEquals(listOf("19"), model.state.value.filteredRoutes.map { it.routeNo })

        model.toggleSavedRoute(19)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(model.state.value.filteredRoutes.isEmpty())

        model.setQuery("")
        assertEquals(listOf(35, 10), model.state.value.filteredStops.map { it.stationId })
        assertEquals(listOf("01"), model.state.value.filteredRoutes.map { it.routeNo })
    }

    @Test
    fun retryRecoversFromObserveError() {
        val stopsRepo = FakeFavoriteStopsRepo(failObserve = true)
        val routesRepo = FakeFavoriteRoutesRepo()
        val model = FavoritesViewModel(
            favoriteStopsRepository = stopsRepo,
            favoriteRoutesRepository = routesRepo,
            dataRepository = dataRepo(),
            computeDispatcher = Dispatchers.Unconfined
        )
        shadowOf(Looper.getMainLooper()).idle()
        assertNotNull(model.state.value.errorMessage)

        stopsRepo.failObserve = false
        model.retry()
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse(model.state.value.loading)
        assertNull(model.state.value.errorMessage)
        assertTrue(model.state.value.savedStops.isEmpty())
        assertTrue(model.state.value.savedRoutes.isEmpty())
    }
}
