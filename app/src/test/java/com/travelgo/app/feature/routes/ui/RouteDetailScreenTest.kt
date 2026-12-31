package com.travelgo.app.feature.routes.ui

import android.app.Application
import android.os.Looper
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.SavedStateHandle
import com.travelgo.app.acceptance.readTestBaselineResource
import com.travelgo.app.core.baseline.AssetDataRepository
import com.travelgo.app.core.designsystem.map.MapFocusOverlay
import com.travelgo.app.core.designsystem.map.MapLineRole
import com.travelgo.app.core.designsystem.map.MapMarkerRole
import com.travelgo.app.core.designsystem.map.MapSimulatedRouteRef
import com.travelgo.app.core.designsystem.theme.TravelGoTheme
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.FavoriteRoutesRepository
import com.travelgo.app.core.domain.SimulatedBusTracker
import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.feature.routes.domain.detail
import com.travelgo.app.testutil.findMapView
import com.travelgo.app.testutil.settleImmediateFrames
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@Config(sdk = [34], fontScale = 1.0f, application = Application::class)
class RouteDetailScreenTest : RouteDetailChecks()

@Config(sdk = [34], fontScale = 1.3f, application = Application::class)
class RouteDetailLargeFontTest : RouteDetailChecks()

@RunWith(RobolectricTestRunner::class)
abstract class RouteDetailChecks {
    @get:Rule val compose = createComposeRule()

    @Test fun checksDirectionsFaresBookmarkAndOmitsFindRoute() {
        val data = runBlocking {
            AssetDataRepository(::readTestBaselineResource).loadBaseline()
        }
        val stops = data.stops.associateBy { it.id }
        fun ready(code: String): RouteDetailState.Ready {
            val route = data.routes.single { it.routeNo == code }
            return RouteDetailState.Ready(
                route = route,
                directions = route.directionIds.map { id ->
                    data.directions.single { it.id == id }.detail(stops)
                }
            )
        }

        var state by mutableStateOf(ready("01"))
        var station = -1
        var toggledBookmark = false

        compose.setContent {
            TravelGoTheme {
                RouteDetailScreen(
                    state = state,
                    onBack = {},
                    onSelect = { state = state.copy(selected = it) },
                    onStation = { station = it },
                    onRetry = {},
                    onToggleSaved = {
                        toggledBookmark = true
                        state = state.copy(isSaved = !state.isSaved)
                    }
                )
            }
        }
        val list = compose.onNodeWithTag("route-detail")
        compose.onNodeWithTag("route-detail-title").assertIsDisplayed()
        compose.onNodeWithText("5.000đ", substring = true).assertIsDisplayed()
        compose.onNodeWithTag("route-detail-bookmark").performClick()
        assertTrue(toggledBookmark)

        list.performScrollToNode(hasTestTag("route-direction-tab-1"))
        compose.onNodeWithTag("route-direction-tab-1").performClick().assertIsSelected()
        compose.onNodeWithText(state.directions[1].title).assertDoesNotExist()
        compose.onNodeWithTag("illustrations").assertDoesNotExist()
        list.performScrollToNode(hasTestTag("route-direction-tab-0"))
        compose.onNodeWithTag("route-direction-tab-0").performClick()
        compose.onNodeWithText(state.directions[0].title).assertDoesNotExist()

        val firstStop = state.directions.first().visits.first().stop
        list.performScrollToNode(hasTestTag("route-detail-stops-list"))
        compose.onNodeWithTag("route-detail-stops-list").performScrollToNode(hasText(firstStop.name))
        compose.onNodeWithText(firstStop.name).performClick()
        assertEquals(firstStop.id, station)

        compose.onNodeWithTag("route-detail-find-route").assertDoesNotExist()
        compose.onNodeWithText("Tìm đường").assertDoesNotExist()

        list.performScrollToIndex(0)
        compose.runOnIdle { state = ready("D4") }
        compose.onNodeWithText("7.000đ", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Chỉ có 1 chiều").assertDoesNotExist()
    }

    @Test fun stopsListHasBoundedScrollableHeight() {
        val data = runBlocking {
            AssetDataRepository(::readTestBaselineResource).loadBaseline()
        }
        val stops = data.stops.associateBy { it.id }
        val route = data.routes.single { it.routeNo == "01" }
        val state = RouteDetailState.Ready(
            route = route,
            directions = route.directionIds.map { id ->
                data.directions.single { it.id == id }.detail(stops)
            }
        )
        compose.setContent {
            TravelGoTheme {
                RouteDetailScreen(
                    state = state,
                    onBack = {},
                    onSelect = {},
                    onStation = {},
                    onRetry = {}
                )
            }
        }
        val outer = compose.onNodeWithTag("route-detail")
        outer.performScrollToNode(hasTestTag("route-detail-stops-list"))
        val stopsList = compose.onNodeWithTag("route-detail-stops-list")
        stopsList.assertExists()
        val heightDp = with(compose.density) {
            stopsList.fetchSemanticsNode().size.height.toDp().value
        }
        assertTrue("Expected bounded stops list height (<= 340dp), was ${heightDp}dp", heightDp <= 340f)
        val lastStop = state.directions.first().visits.last().stop.name
        stopsList.performScrollToNode(hasText(lastStop))
        compose.onNodeWithText(lastStop).assertExists()
    }

    @Test fun longRouteTitleStaysCompactSingleLineInHeader() {
        val data = runBlocking {
            AssetDataRepository(::readTestBaselineResource).loadBaseline()
        }
        val stops = data.stops.associateBy { it.id }
        val baseRoute = data.routes.single { it.routeNo == "01" }
        val longRoute = baseRoute.copy(
            name = "Bến Xe Buýt Sài Gòn - Khu Chế Xuất Linh Trung - Đại Học Quốc Gia TP.HCM"
        )
        val state = RouteDetailState.Ready(
            route = longRoute,
            directions = baseRoute.directionIds.map { id ->
                data.directions.single { it.id == id }.detail(stops)
            }
        )
        compose.setContent {
            TravelGoTheme {
                RouteDetailScreen(
                    state = state,
                    onBack = {},
                    onSelect = {},
                    onStation = {},
                    onRetry = {}
                )
            }
        }
        val titleNode = compose.onNodeWithTag("route-detail-title").assertIsDisplayed()
        val fontScale = compose.density.fontScale
        val heightDp = with(compose.density) {
            titleNode.fetchSemanticsNode().size.height.toDp().value
        }
        assertTrue(
            "Expected single-line 16sp route header title (<= ${36f * fontScale}dp), got ${heightDp}dp",
            heightDp <= 36f * fontScale
        )
        compose.onNodeWithTag("route-detail-meta").assertIsDisplayed()
    }

    @Test fun openOnMapButtonEmitsFullRouteOverlayWithStartIntermediateAndEndStops() {
        val data = runBlocking {
            AssetDataRepository(::readTestBaselineResource).loadBaseline()
        }
        val stops = data.stops.associateBy { it.id }
        val route = data.routes.single { it.routeNo == "01" }
        val direction = data.directions.single { it.id == route.directionIds.first() }.detail(stops)
        val state = RouteDetailState.Ready(
            route = route,
            directions = route.directionIds.map { id ->
                data.directions.single { it.id == id }.detail(stops)
            }
        )
        var openedOverlay: MapFocusOverlay? = null

        compose.setContent {
            TravelGoTheme {
                RouteDetailScreen(
                    state = state,
                    onBack = {},
                    onSelect = {},
                    onStation = {},
                    onRetry = {},
                    onOpenOnMap = { openedOverlay = it }
                )
            }
        }

        compose.onNodeWithTag("route-detail-open-map").assertIsDisplayed().performClick()

        val overlay = openedOverlay
        assertTrue("Expected onOpenOnMap to receive focus overlay", overlay != null)
        assertEquals("Tuyến 01", overlay!!.title)
        assertEquals(listOf("Chiều đi", "Chiều về", "Cả 2"), overlay.layers.map { it.label })
        assertEquals(0, overlay.activeLayerIndex)
        assertEquals(direction.visits.size, overlay.activeMarkers.size)
        assertEquals(1, overlay.activeMarkers.count { it.role == MapMarkerRole.Secondary })
        assertEquals(1, overlay.activeMarkers.count { it.role == MapMarkerRole.Neutral })
        assertEquals(
            direction.visits.size - 2,
            overlay.activeMarkers.count { it.role == MapMarkerRole.Intermediate }
        )
        assertTrue(overlay.layers[2].polylines.any { it.role == MapLineRole.Outbound })
        assertTrue(overlay.layers[2].polylines.any { it.role == MapLineRole.Return })
        assertEquals(0, overlay.layers[2].markers.count { it.role == MapMarkerRole.Neutral })
        assertEquals(MapSimulatedRouteRef(route.id, 0), overlay.layers[0].simulatedRoute)
        assertEquals(MapSimulatedRouteRef(route.id, 1), overlay.layers[1].simulatedRoute)
        assertEquals(MapSimulatedRouteRef(route.id, null), overlay.layers[2].simulatedRoute)
        assertTrue(overlay.activePolylines.isNotEmpty())
    }

    @Test fun singleReturnOnlyDirectionRouteDisplaysChieuVeTabLabel() {
        val data = runBlocking {
            AssetDataRepository(::readTestBaselineResource).loadBaseline()
        }
        val stops = data.stops.associateBy { it.id }
        val route = data.routes.single { it.routeNo == "01" }
        val returnOnlyDir = data.directions
            .single { it.routeId == route.id && it.direction == 1 }
            .detail(stops)
        val state = RouteDetailState.Ready(
            route = route,
            directions = listOf(returnOnlyDir),
            selected = 0
        )

        compose.setContent {
            TravelGoTheme {
                RouteDetailScreen(
                    state = state,
                    onBack = {},
                    onSelect = {},
                    onStation = {},
                    onRetry = {}
                )
            }
        }

        compose.onNodeWithTag("route-detail").performScrollToNode(hasTestTag("route-direction-tab-0"))
        compose.onNodeWithText("Chiều về").assertIsDisplayed()
        compose.onNodeWithText("Chiều đi").assertDoesNotExist()
    }

    @Test fun miniMapShowsMovingBusesUpdatesOnClockTickSwitchesDirectionAndOmitsSimulationLabel() {
        val data = runBlocking {
            AssetDataRepository(::readTestBaselineResource).loadBaseline()
        }
        val stops = data.stops.associateBy { it.id }
        val route = data.routes.single { it.routeNo == "01" }
        val rawDirections = route.directionIds.map { id -> data.directions.single { it.id == id } }
        val tracker = SimulatedBusTracker.forRoute(route, rawDirections, stops)
        var state by mutableStateOf(
            RouteDetailState.Ready(
                route = route,
                directions = rawDirections.map { it.detail(stops) },
                selected = 0,
                busTracker = tracker
            )
        )
        var currentTime = 100_000L
        var hostView: View? = null

        compose.mainClock.autoAdvance = false
        compose.setContent {
            hostView = LocalView.current
            TravelGoTheme {
                RouteDetailScreen(
                    state = state,
                    onBack = {},
                    onSelect = { state = state.copy(selected = it) },
                    onStation = {},
                    onRetry = {},
                    nowMillisProvider = { currentTime }
                )
            }
        }

        compose.settleImmediateFrames()
        compose.onNodeWithText("Mô phỏng", substring = true, ignoreCase = true).assertDoesNotExist()

        val map = compose.runOnIdle { findMapView(hostView!!.rootView)!! }
        fun simBusMarkers(): List<Marker> = map.overlays
            .filterIsInstance<Marker>()
            .filter { it.id?.startsWith("sim-bus-") == true }

        val expectedDir0T0 = tracker.busesForRoute(route.id, directionIndex = 0, nowMillis = 100_000L)
        assertTrue("Precondition: route 01 outbound has simulated buses", expectedDir0T0.isNotEmpty())

        lateinit var firstPolyline: Polyline
        compose.runOnIdle {
            firstPolyline = map.overlays.filterIsInstance<Polyline>().first()
            val markers = simBusMarkers()
            assertEquals(expectedDir0T0.map { it.id }.toSet(), markers.map { it.id }.toSet())
            markers.forEach { marker ->
                val expected = expectedDir0T0.single { it.id == marker.id }
                assertEquals(expected.position.latitude, marker.position.latitude, 1e-5)
                assertEquals(expected.position.longitude, marker.position.longitude, 1e-5)
                assertEquals(null, marker.infoWindow)
            }
        }

        // Advance simulation clock -> buses move in-place without recreating polylines
        currentTime = 108_000L
        compose.mainClock.advanceTimeBy(1_000L)
        compose.settleImmediateFrames()

        val expectedDir0T1 = tracker.busesForRoute(route.id, directionIndex = 0, nowMillis = 108_000L)
        compose.runOnIdle {
            assertSame(
                "Mini-map polyline must not be rebuilt on simulation clock ticks",
                firstPolyline,
                map.overlays.filterIsInstance<Polyline>().first()
            )
            val markers = simBusMarkers()
            assertEquals(expectedDir0T1.map { it.id }.toSet(), markers.map { it.id }.toSet())
            val anyMoved = markers.any { marker ->
                val before = expectedDir0T0.single { it.id == marker.id }.position
                kotlin.math.abs(marker.position.latitude - before.latitude) > 1e-6 ||
                    kotlin.math.abs(marker.position.longitude - before.longitude) > 1e-6
            }
            assertTrue("Expected at least one moving bus to advance after clock tick", anyMoved)
        }

        // Switch to Chiều về -> mini-map immediately swaps to direction 1 buses
        compose.runOnUiThread { state = state.copy(selected = 1) }
        compose.settleImmediateFrames()

        val expectedDir1 = tracker.busesForRoute(route.id, directionIndex = 1, nowMillis = 108_000L)
        assertTrue("Precondition: route 01 return has simulated buses", expectedDir1.isNotEmpty())
        compose.runOnIdle {
            val markers = simBusMarkers()
            assertEquals(expectedDir1.map { it.id }.toSet(), markers.map { it.id }.toSet())
            assertTrue(markers.all { it.id.startsWith("sim-bus-${route.id}-1-") })
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RouteDetailViewModelTest {
    @Test fun loadsRouteFromSavedStateHandleSwitchesDirectionAndTogglesSaved() {
        val baseline = runBlocking {
            AssetDataRepository(::readTestBaselineResource).loadBaseline()
        }
        val route01 = baseline.routes.single { it.routeNo == "01" }
        var shouldFail = true
        val repo = object : DataRepository {
            override suspend fun loadBaseline(): BaselineData {
                if (shouldFail) error("IO error")
                return baseline
            }
        }
        val savedFlow = MutableStateFlow(emptySet<Int>())
        val favRoutesRepo = object : FavoriteRoutesRepository {
            override fun observeSavedRouteIds(): Flow<Set<Int>> = savedFlow
            override suspend fun toggle(routeId: Int): Boolean {
                val next = if (routeId in savedFlow.value) savedFlow.value - routeId else savedFlow.value + routeId
                savedFlow.value = next
                return routeId in next
            }
            override suspend fun isSaved(routeId: Int): Boolean = routeId in savedFlow.value
        }

        val model = RouteDetailViewModel(
            savedStateHandle = SavedStateHandle(mapOf("routeId" to route01.id.toString())),
            repository = repo,
            favoriteRoutesRepository = favRoutesRepo,
            computeDispatcher = kotlinx.coroutines.Dispatchers.Unconfined
        )
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(RouteDetailState.Error, model.state.value)

        shouldFail = false
        model.load()
        shadowOf(Looper.getMainLooper()).idle()

        val ready = model.state.value as RouteDetailState.Ready
        assertEquals(route01.id, ready.route.id)
        assertEquals(0, ready.selected)
        assertFalse(ready.isSaved)
        assertNotNull("RouteDetailState.Ready should initialize busTracker for the route", ready.busTracker)
        assertTrue(
            "Route busTracker should emit outbound buses",
            ready.busTracker!!.busesForRoute(route01.id, directionIndex = 0, nowMillis = 100_000L).isNotEmpty()
        )
        assertTrue(
            "Route busTracker should emit return buses",
            ready.busTracker!!.busesForRoute(route01.id, directionIndex = 1, nowMillis = 100_000L).isNotEmpty()
        )

        model.select(1)
        assertEquals(1, (model.state.value as RouteDetailState.Ready).selected)

        model.toggleSaved()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue((model.state.value as RouteDetailState.Ready).isSaved)
    }

    @Test fun sortsReversedDirectionIdsCanonicallyByDirectionIndex() {
        val baseline = runBlocking {
            AssetDataRepository(::readTestBaselineResource).loadBaseline()
        }
        val route01 = baseline.routes.single { it.routeNo == "01" }
        val reversedRoute = route01.copy(directionIds = route01.directionIds.reversed())
        val reversedBaseline = baseline.copy(
            routes = baseline.routes.map { if (it.id == route01.id) reversedRoute else it }
        )
        val repo = object : DataRepository {
            override suspend fun loadBaseline(): BaselineData = reversedBaseline
        }
        val favRoutesRepo = object : FavoriteRoutesRepository {
            override fun observeSavedRouteIds(): Flow<Set<Int>> = MutableStateFlow(emptySet())
            override suspend fun toggle(routeId: Int): Boolean = false
            override suspend fun isSaved(routeId: Int): Boolean = false
        }

        val model = RouteDetailViewModel(
            savedStateHandle = SavedStateHandle(mapOf("routeId" to route01.id.toString())),
            repository = repo,
            favoriteRoutesRepository = favRoutesRepo,
            computeDispatcher = kotlinx.coroutines.Dispatchers.Unconfined
        )
        shadowOf(Looper.getMainLooper()).idle()

        val ready = model.state.value as RouteDetailState.Ready
        assertEquals(listOf(0, 1), ready.directions.map { it.directionIndex })
    }
}
