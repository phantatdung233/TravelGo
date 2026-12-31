package com.travelgo.app.feature.map.ui

import android.app.Application
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.travelgo.app.acceptance.readTestBaselineResource
import com.travelgo.app.core.baseline.AssetDataRepository
import com.travelgo.app.core.designsystem.map.MapBusDirection
import com.travelgo.app.core.designsystem.map.MapBusMarker
import com.travelgo.app.core.designsystem.map.MapLineRole
import com.travelgo.app.core.designsystem.map.MapMarker
import com.travelgo.app.core.designsystem.map.MapMarkerRole
import com.travelgo.app.core.designsystem.map.MapMode
import com.travelgo.app.core.designsystem.map.MapPolyline
import com.travelgo.app.core.designsystem.map.TravelGoMap
import com.travelgo.app.core.designsystem.theme.TravelGoTheme
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.StationIndex
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.LocationPermissionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@Config(sdk = [34], fontScale = 1.0f, application = Application::class)
class MapScreenTest : MapScreenChecks()

@Config(sdk = [34], fontScale = 1.3f, application = Application::class)
class MapScreenLargeFontTest : MapScreenChecks()

@Config(sdk = [26], fontScale = 1.0f, application = Application::class)
class MapScreenApi26Test : MapScreenChecks()

@Config(sdk = [26], fontScale = 1.3f, application = Application::class)
class MapScreenApi26LargeFontTest : MapScreenChecks()

@RunWith(RobolectricTestRunner::class)
abstract class MapScreenChecks {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun stationSheetShowsPermissionStates() {
        val state = mutableStateOf(MapUiState())
        var settings = 0
        compose.setContent {
            TravelGoTheme {
                StationMap(
                    state = state.value,
                    onOpenSettings = { settings++ },
                    onRetryTiles = {},
                    onTileError = {},
                    onStation = {},
                    onRetry = {}
                )
            }
        }
        for (permission in listOf(LocationPermissionState.Denied, LocationPermissionState.PermanentlyDenied)) {
            compose.runOnIdle { state.value = MapUiState(permission = permission) }
            compose.onNodeWithText(LOCATION_PERMISSION_MESSAGE).assertIsDisplayed()
            compose.onNodeWithText("Mở cài đặt").assertIsDisplayed().performClick()
        }
        assertEquals(2, settings)
        compose.runOnIdle { state.value = MapUiState(permission = LocationPermissionState.Granted) }
        compose.onNodeWithText(LOCATION_PERMISSION_MESSAGE).assertDoesNotExist()
    }

    @Test fun showsLoadingEmptyOfflineAndSuccess() {
        val state = mutableStateOf(MapUiState())
        var retries = 0
        compose.setContent {
            TravelGoTheme {
                MapScreen(
                    state = state.value,
                    onRetryTiles = { retries++ },
                    mapContent = { modifier, _ ->
                        Box(modifier)
                    }
                )
            }
        }
        compose.runOnIdle { state.value = MapUiState(permission = LocationPermissionState.Granted, locating = true) }
        compose.onNodeWithTag("map-gps-loading").assertIsDisplayed()
        compose.onNodeWithText(LOCATION_PERMISSION_MESSAGE).assertDoesNotExist()
        compose.runOnIdle { state.value = MapUiState(permission = LocationPermissionState.Granted) }
        compose.onNodeWithTag("map-screen").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Bản đồ TP.HCM")
        )
        compose.runOnIdle { state.value = state.value.copy(online = false, myLocation = LatLng(10.7, 106.7)) }
        compose.onNodeWithText("Không tải được nền bản đồ").assertIsDisplayed()
        compose.onNodeWithText("Thử lại").performClick()
        assertEquals(1, retries)
        compose.onNodeWithText("© OpenStreetMap contributors").assertDoesNotExist()
        compose.runOnIdle { state.value = state.value.copy(online = true) }
        compose.onNodeWithTag("map-screen").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Bản đồ sẵn sàng")
        )
        compose.onNodeWithContentDescription("Về vị trí của tôi").assertIsDisplayed()
    }

    @Test fun routeRecoversWhenGpsIsEnabledWhileMapRemainsOpen() {
        org.robolectric.Shadows.shadowOf(compose.activity.application).grantPermissions(
            android.Manifest.permission.ACCESS_FINE_LOCATION,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        )
        compose.activity.getSharedPreferences("map-permission", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("requested", true).commit()
        val manager = compose.activity.getSystemService(android.location.LocationManager::class.java)
        val shadowManager = org.robolectric.Shadows.shadowOf(manager)
        shadowManager.setProviderEnabled(android.location.LocationManager.GPS_PROVIDER, false)
        shadowManager.setProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER, false)
        val mapModel = MapViewModel(
            dataRepository = object : DataRepository {
                override suspend fun loadBaseline() = fakeMapBaseline()
            },
            stationPreferencesStore = FakeStationPreferencesStore(),
            computeDispatcher = Dispatchers.Unconfined
        )
        compose.setContent { TravelGoTheme { MapRoute(model = mapModel) } }
        compose.runOnIdle {
            shadowManager.setProviderEnabled(android.location.LocationManager.GPS_PROVIDER, true)
            shadowManager.simulateLocation(
                android.location.Location(android.location.LocationManager.GPS_PROVIDER).apply {
                    latitude = 10.7769
                    longitude = 106.7009
                    time = System.currentTimeMillis()
                    elapsedRealtimeNanos = android.os.SystemClock.elapsedRealtimeNanos()
                }
            )
        }
        compose.onNodeWithContentDescription("Về vị trí của tôi").assertIsEnabled()
    }

    private fun findMap(view: View): MapView? {
        if (view is MapView) return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                findMap(view.getChildAt(index))?.let { return it }
            }
        }
        return null
    }

    @Test fun changingSelectionReusesMarkers() {
        var selected by mutableIntStateOf(0)
        val points = listOf(LatLng(10.77, 106.70), LatLng(10.78, 106.71))
        compose.setContent {
            TravelGoTheme { TravelGoMap(points = points, highlightedIndex = selected, offline = true) }
        }
        val map = compose.runOnIdle { findMap(compose.activity.window.decorView)!! }
        fun markers() = map.overlays.filterIsInstance<org.osmdroid.views.overlay.Marker>().filter { it.isEnabled }
        val original = compose.runOnIdle { markers().also { selected = 1 } }
        compose.runOnIdle {
            assertEquals(2, original.size)
            assertSame(original.first(), markers().last())
            assertSame(original.last(), markers().first())
        }
    }

    @Test fun restoresCameraAndPreservesEmptyPoints() {
        val restore = StateRestorationTester(compose)
        restore.setContent {
            TravelGoTheme { TravelGoMap(offline = true, modifier = Modifier.testTag("native-map")) }
        }
        compose.runOnIdle {
            val map = findMap(compose.activity.window.decorView)!!
            assertEquals(10.7769, map.mapCenter.latitude, 0.001)
            assertEquals(106.7009, map.mapCenter.longitude, 0.001)
            assertEquals(12.0, map.zoomLevelDouble, 0.01)
            map.controller.setZoom(15.0)
            map.controller.setCenter(GeoPoint(10.85, 106.75))
        }
        restore.emulateSavedInstanceStateRestore()
        compose.runOnIdle {
            val map = findMap(compose.activity.window.decorView)!!
            assertEquals(10.85, map.mapCenter.latitude, 0.001)
            assertEquals(106.75, map.mapCenter.longitude, 0.001)
            assertEquals(15.0, map.zoomLevelDouble, 0.01)
        }
        compose.onNodeWithText("© OpenStreetMap contributors").assertDoesNotExist()
    }

    @Test fun previewLocksDragAndHidesOsmBadge() {
        compose.setContent {
            TravelGoTheme { TravelGoMap(mode = MapMode.Preview, offline = true) }
        }
        compose.runOnIdle {
            val map = findMap(compose.activity.window.decorView)!!
            val before = map.mapCenter
            for ((action, x) in listOf(
                MotionEvent.ACTION_DOWN to 100f,
                MotionEvent.ACTION_MOVE to 220f,
                MotionEvent.ACTION_UP to 220f
            )) {
                val event = MotionEvent.obtain(0, 100, action, x, 100f, 0)
                map.dispatchTouchEvent(event)
                event.recycle()
            }
            assertEquals(before.latitude, map.mapCenter.latitude, 0.0001)
            assertEquals(before.longitude, map.mapCenter.longitude, 0.0001)
            assertEquals(12.0, map.zoomLevelDouble, 0.01)
        }
        compose.onNodeWithText("© OpenStreetMap contributors").assertDoesNotExist()
    }

    @Test fun initialCenterIsNotOverriddenByMyLocation() {
        val target = LatLng(10.866, 106.803)
        val myLoc = LatLng(10.772, 106.698)
        compose.setContent {
            TravelGoTheme {
                TravelGoMap(
                    myLocation = myLoc,
                    initialCenter = target,
                    initialZoom = 15.0,
                    offline = true
                )
            }
        }
        compose.runOnIdle {
            val map = findMap(compose.activity.window.decorView)!!
            assertEquals(target.latitude, map.mapCenter.latitude, 0.001)
            assertEquals(target.longitude, map.mapCenter.longitude, 0.001)
            assertEquals(15.0, map.zoomLevelDouble, 0.01)
        }
    }

    @Test fun rendersStyledMarkersAndPolylinesWithLabels() {
        val origin = LatLng(10.770, 106.696)
        val board = LatLng(10.772, 106.698)
        val alight = LatLng(10.790, 106.716)
        compose.setContent {
            TravelGoTheme {
                TravelGoMap(
                    polylines = listOf(
                        MapPolyline(
                            listOf(origin, board),
                            MapLineRole.Walking,
                            dashed = true
                        ),
                        MapPolyline(
                            listOf(board, alight),
                            MapLineRole.Primary,
                            dashed = false
                        )
                    ),
                    styledMarkers = listOf(
                        MapMarker(origin, MapMarkerRole.Secondary, "Điểm đi"),
                        MapMarker(board, MapMarkerRole.Primary, "Trạm lên"),
                        MapMarker(alight, MapMarkerRole.Error, "Trạm xuống")
                    ),
                    cameraPoints = listOf(origin, alight),
                    offline = true
                )
            }
        }
        compose.runOnIdle {
            val map = findMap(compose.activity.window.decorView)!!
            val markerTitles = map.overlays
                .filterIsInstance<org.osmdroid.views.overlay.Marker>()
                .filter { it.isEnabled }
                .map { it.title }
            assertEquals(listOf("Điểm đi", "Trạm lên", "Trạm xuống"), markerTitles)
            val lines = map.overlays.filterIsInstance<org.osmdroid.views.overlay.Polyline>()
            assertEquals(2, lines.size)
        }
    }

    @Test fun transientTileFailureWhileOnlineDoesNotDisableTileOverlay() {
        var state by mutableStateOf(
            MapUiState(
                permission = LocationPermissionState.Granted,
                myLocation = LatLng(10.7769, 106.7009),
                online = true
            )
        )
        compose.setContent {
            TravelGoTheme {
                MapScreen(
                    state = state,
                    onRetryTiles = { state = state.copy(tileError = false) },
                    onTileError = { failed -> state = state.copy(tileError = failed) }
                )
            }
        }
        val map = compose.runOnIdle { findMap(compose.activity.window.decorView)!! }
        compose.runOnIdle {
            assertTrue("Map tiles should scale to DPI to prevent queue overflow", map.isTilesScaledToDpi)
            val msg = android.os.Message.obtain(
                null,
                org.osmdroid.tileprovider.MapTileProviderBase.MAPTILE_FAIL_ID
            )
            map.tileProvider.tileRequestCompleteHandlers.toList().forEach { handler ->
                handler?.dispatchMessage(android.os.Message.obtain(msg))
            }
            msg.recycle()
        }
        compose.runOnIdle {
            assertTrue(
                "A single transient tile failure while online must not disable tilesOverlay",
                map.overlayManager.tilesOverlay.isEnabled
            )
            assertTrue(
                "A single transient tile failure while online must not disable data connection",
                map.useDataConnection()
            )
        }
    }

    @Test fun usesNonNormalizedOsmTileSourceAndDistinctStopVsLocationMarkers() {
        val points = listOf(LatLng(10.770, 106.696), LatLng(10.775, 106.701))
        val myLoc = LatLng(10.772, 106.698)
        compose.setContent {
            TravelGoTheme {
                TravelGoMap(
                    points = points,
                    myLocation = myLoc,
                    highlightedIndex = 0,
                    onPointClick = {},
                    offline = true
                )
            }
        }
        compose.runOnIdle {
            val map = findMap(compose.activity.window.decorView)!!
            val source = map.tileProvider.tileSource as org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
            assertFalse(
                "OSM tile source must not set FLAG_USER_AGENT_NORMALIZED (which sends blocked com.example.* package UA)",
                source.tileSourcePolicy.normalizesUserAgent()
            )
            val ua = org.osmdroid.config.Configuration.getInstance().userAgentValue
            assertTrue("Expected TravelGo User-Agent, was '$ua'", ua.startsWith("TravelGo/"))
            assertFalse("User-Agent must not leak com.example package name", ua.contains("com.example."))
            assertTrue(source.tileSourcePolicy.acceptsUserAgent(ua))

            val markers = map.overlays
                .filterIsInstance<org.osmdroid.views.overlay.Marker>()
                .filter { it.isEnabled }
            assertEquals(3, markers.size)
            val unselectedStopIcon = markers.first().icon!!
            val locationIcon = markers.first { it.position.latitude == myLoc.latitude }.icon!!
            val selectedStopIcon = markers.last().icon!!

            assertTrue(
                "Bus stop pin should be taller than wide (${unselectedStopIcon.intrinsicWidth}x${unselectedStopIcon.intrinsicHeight})",
                unselectedStopIcon.intrinsicHeight > unselectedStopIcon.intrinsicWidth
            )
            assertTrue(
                "Selected stop pin should be taller than unselected pin",
                selectedStopIcon.intrinsicHeight > unselectedStopIcon.intrinsicHeight
            )
            assertEquals(
                "GPS puck should be circular (equal width and height)",
                locationIcon.intrinsicWidth,
                locationIcon.intrinsicHeight
            )
            assertNotSame(unselectedStopIcon, locationIcon)
        }
    }

    @Test fun stationMapDrawsDashedLineFromLocationToSelectedStopAndIgnoresEmptyMapTap() {
        val baseline = runBlocking {
            AssetDataRepository(::readTestBaselineResource).loadBaseline()
        }
        val index = StationIndex(baseline)
        val stop = index.stops.getValue(35)
        val myLoc = LatLng(stop.location.latitude + 0.002, stop.location.longitude + 0.002)
        var state by mutableStateOf(
            MapUiState(
                permission = LocationPermissionState.Granted,
                myLocation = myLoc,
                online = false,
                index = index,
                radius = 500,
                selectedStopId = stop.id
            )
        )
        compose.setContent {
            TravelGoTheme {
                StationMap(
                    state = state,
                    onOpenSettings = {},
                    onRetryTiles = {},
                    onTileError = {},
                    onStation = {},
                    onRetry = {},
                    onSelectStop = { state = state.copy(selectedStopId = it) }
                )
            }
        }

        compose.runOnIdle {
            val map = findMap(compose.activity.window.decorView)!!
            val polylines = map.overlays.filterIsInstance<org.osmdroid.views.overlay.Polyline>()
            assertEquals("Expected 1 dashed walking line from GPS to selected stop", 1, polylines.size)
            val line = polylines.single()
            assertNotNull("Line to selected stop must be dashed", line.outlinePaint.pathEffect)
            assertEquals(2, line.actualPoints.size)
            assertEquals(myLoc.latitude, line.actualPoints[0].latitude, 1e-5)
            assertEquals(myLoc.longitude, line.actualPoints[0].longitude, 1e-5)
            assertEquals(stop.location.latitude, line.actualPoints[1].latitude, 1e-5)
            assertEquals(stop.location.longitude, line.actualPoints[1].longitude, 1e-5)

            val markersBefore = map.overlays
                .filterIsInstance<org.osmdroid.views.overlay.Marker>()
                .count { it.isEnabled }
            val eventsOverlay = map.overlays
                .filterIsInstance<org.osmdroid.views.overlay.MapEventsOverlay>()
                .single()
            val receiverField = org.osmdroid.views.overlay.MapEventsOverlay::class.java
                .getDeclaredField("mReceiver")
                .apply { isAccessible = true }
            val receiver = receiverField.get(eventsOverlay) as org.osmdroid.events.MapEventsReceiver
            receiver.singleTapConfirmedHelper(GeoPoint(10.0, 106.0))
            val markersAfter = map.overlays
                .filterIsInstance<org.osmdroid.views.overlay.Marker>()
                .count { it.isEnabled }
            assertEquals("Empty map tap must not drop a new pin marker", markersBefore, markersAfter)
        }
    }

    @Test fun panningMapToAnotherAreaLoadsStopsAroundNewCenterWithoutSnappingBack() {
        val baseline = runBlocking {
            AssetDataRepository(::readTestBaselineResource).loadBaseline()
        }
        val index = StationIndex(baseline)
        val stop35 = index.stops.getValue(35)
        val myLoc = LatLng(stop35.location.latitude + 0.001, stop35.location.longitude + 0.001)
        val farArea = LatLng(10.866, 106.803) // Khu vực Suối Tiên (~15 km từ Bến Thành)

        var state by mutableStateOf(
            MapUiState(
                permission = LocationPermissionState.Granted,
                myLocation = myLoc,
                online = false,
                index = index,
                radius = 500,
                selectedStopId = stop35.id
            )
        )
        compose.setContent {
            TravelGoTheme {
                StationMap(
                    state = state,
                    onOpenSettings = {},
                    onRetryTiles = {},
                    onTileError = {},
                    onStation = {},
                    onRetry = {},
                    onSelectStop = { state = state.copy(selectedStopId = it) }
                )
            }
        }

        val map = compose.runOnIdle { findMap(compose.activity.window.decorView)!! }
        compose.runOnIdle {
            map.controller.setCenter(GeoPoint(farArea.latitude, farArea.longitude))
        }
        compose.waitForIdle()

        compose.runOnIdle {
            val stopMarkers = map.overlays
                .filterIsInstance<org.osmdroid.views.overlay.Marker>()
                .filter { it.isEnabled }
            val hasNearFarArea = stopMarkers.any { marker ->
                com.travelgo.app.core.domain.haversineMeters(
                    LatLng(marker.position.latitude, marker.position.longitude),
                    farArea
                ) <= 1_500.0
            }
            assertTrue(
                "Expected bus stop markers near panned area ($farArea), got centers: " +
                    stopMarkers.take(5).map { "${it.position.latitude},${it.position.longitude}" },
                hasNearFarArea
            )
            val centerDistance = com.travelgo.app.core.domain.haversineMeters(
                LatLng(map.mapCenter.latitude, map.mapCenter.longitude),
                farArea
            )
            assertTrue(
                "Expected map camera to stay near panned area instead of snapping back (distance=${centerDistance}m)",
                centerDistance < 500.0
            )
        }
    }

    @Test fun tappingDashedLineNeverOpensSpeechBubbleInfoWindow() {
        val baseline = runBlocking {
            AssetDataRepository(::readTestBaselineResource).loadBaseline()
        }
        val index = StationIndex(baseline)
        val stop = index.stops.getValue(35)
        val myLoc = LatLng(stop.location.latitude + 0.002, stop.location.longitude + 0.002)
        val state = MapUiState(
            permission = LocationPermissionState.Granted,
            myLocation = myLoc,
            online = false,
            index = index,
            radius = 500,
            selectedStopId = stop.id
        )
        compose.setContent {
            TravelGoTheme {
                StationMap(
                    state = state,
                    onOpenSettings = {},
                    onRetryTiles = {},
                    onTileError = {},
                    onStation = {},
                    onRetry = {}
                )
            }
        }

        compose.runOnIdle {
            val map = findMap(compose.activity.window.decorView)!!
            val line = map.overlays.filterIsInstance<org.osmdroid.views.overlay.Polyline>().single()
            assertEquals(
                "Dashed walking polyline must not attach a default speech-bubble InfoWindow",
                null,
                line.infoWindow
            )
            val midpoint = GeoPoint(
                (myLoc.latitude + stop.location.latitude) / 2.0,
                (myLoc.longitude + stop.location.longitude) / 2.0
            )
            val screenPoint = android.graphics.Point()
            map.projection.toPixels(midpoint, screenPoint)
            val tapEvent = MotionEvent.obtain(
                0L,
                10L,
                MotionEvent.ACTION_UP,
                screenPoint.x.toFloat(),
                screenPoint.y.toFloat(),
                0
            )
            try {
                val consumed = line.onSingleTapConfirmed(tapEvent, map)
                assertFalse("Tapping dashed walking polyline must not consume tap to show bubble", consumed)
                assertFalse("Tapping dashed walking polyline must not open an InfoWindow", line.isInfoWindowOpen)
            } finally {
                tapEvent.recycle()
            }
        }
    }

    @Test fun movingBusMarkersUpdateInPlaceWithoutRebuildingOverlaysStayBelowLocationAndIgnoreTaps() {
        val start = LatLng(10.770, 106.696)
        val end = LatLng(10.790, 106.716)
        val myLoc = LatLng(10.780, 106.706)
        val bus0Pos1 = LatLng(10.774, 106.700)
        val bus1Pos1 = LatLng(10.785, 106.710)
        val bus0Pos2 = LatLng(10.776, 106.702)
        val bus1Pos2 = LatLng(10.783, 106.708)

        var polylines by mutableStateOf(
            listOf(MapPolyline(listOf(start, end), MapLineRole.Outbound, dashed = false))
        )
        var buses by mutableStateOf(
            listOf(
                MapBusMarker("sim-bus-1-0-0", bus0Pos1, bearingDegrees = 0f, direction = MapBusDirection.Outbound),
                MapBusMarker("sim-bus-1-1-0", bus1Pos1, bearingDegrees = 180f, direction = MapBusDirection.Return)
            )
        )

        compose.setContent {
            TravelGoTheme {
                TravelGoMap(
                    polylines = polylines,
                    styledMarkers = listOf(
                        MapMarker(start, MapMarkerRole.Secondary, "Đầu tuyến"),
                        MapMarker(end, MapMarkerRole.Neutral, "Cuối tuyến")
                    ),
                    busMarkers = buses,
                    myLocation = myLoc,
                    cameraPoints = listOf(start, end),
                    offline = true
                )
            }
        }

        val map = compose.runOnIdle { findMap(compose.activity.window.decorView)!! }
        fun busOverlayById(id: String): org.osmdroid.views.overlay.Marker? =
            map.overlays.filterIsInstance<org.osmdroid.views.overlay.Marker>().find { it.id == id }

        lateinit var initialPolyline: org.osmdroid.views.overlay.Polyline
        lateinit var initialStartMarker: org.osmdroid.views.overlay.Marker
        lateinit var initialBus0: org.osmdroid.views.overlay.Marker
        lateinit var initialBus1: org.osmdroid.views.overlay.Marker
        lateinit var initialBus0Icon: android.graphics.drawable.Drawable

        compose.runOnIdle {
            initialPolyline = map.overlays.filterIsInstance<org.osmdroid.views.overlay.Polyline>().single()
            initialStartMarker = map.overlays.filterIsInstance<org.osmdroid.views.overlay.Marker>()
                .single { it.title == "Đầu tuyến" }
            val endMarker = map.overlays.filterIsInstance<org.osmdroid.views.overlay.Marker>()
                .single { it.title == "Cuối tuyến" }
            val locationMarker = map.overlays.filterIsInstance<org.osmdroid.views.overlay.Marker>()
                .single {
                    it.isEnabled &&
                        kotlin.math.abs(it.position.latitude - myLoc.latitude) < 1e-6 &&
                        kotlin.math.abs(it.position.longitude - myLoc.longitude) < 1e-6
                }

            initialBus0 = busOverlayById("sim-bus-1-0-0")!!
            initialBus1 = busOverlayById("sim-bus-1-1-0")!!
            initialBus0Icon = initialBus0.icon!!

            // Z-order: polylines < styled markers < moving buses < user location marker
            val polyIdx = map.overlays.indexOf(initialPolyline)
            val endIdx = map.overlays.indexOf(endMarker)
            val bus0Idx = map.overlays.indexOf(initialBus0)
            val bus1Idx = map.overlays.indexOf(initialBus1)
            val locIdx = map.overlays.indexOf(locationMarker)
            assertTrue("Polyline must be below styled markers", polyIdx < endIdx)
            assertTrue("Bus 0 must be above styled markers", endIdx < bus0Idx)
            assertTrue("Bus 1 must be above styled markers", endIdx < bus1Idx)
            assertTrue("Bus 0 must be below user location marker", bus0Idx < locIdx)
            assertTrue("Bus 1 must be below user location marker", bus1Idx < locIdx)

            // Zero InfoWindow and zero tap popup
            assertEquals(null, initialBus0.infoWindow)
            assertEquals(null, initialBus1.infoWindow)
            val screenPoint = android.graphics.Point()
            map.projection.toPixels(initialBus0.position, screenPoint)
            val tapEvent = MotionEvent.obtain(
                0L, 10L, MotionEvent.ACTION_UP,
                screenPoint.x.toFloat(), screenPoint.y.toFloat(), 0
            )
            try {
                assertFalse("Tapping a moving bus must not consume tap", initialBus0.onSingleTapConfirmed(tapEvent, map))
                assertFalse("Tapping a moving bus must never open InfoWindow", initialBus0.isInfoWindowOpen)
            } finally {
                tapEvent.recycle()
            }
        }

        // Tick 2: update bus positions & bearings -> MUST update in-place without rebuilding polylines/markers
        compose.runOnIdle {
            buses = listOf(
                MapBusMarker("sim-bus-1-0-0", bus0Pos2, bearingDegrees = 90f, direction = MapBusDirection.Outbound),
                MapBusMarker("sim-bus-1-1-0", bus1Pos2, bearingDegrees = 270f, direction = MapBusDirection.Return)
            )
        }
        compose.runOnIdle {
            val currentPolyline = map.overlays.filterIsInstance<org.osmdroid.views.overlay.Polyline>().single()
            val currentStartMarker = map.overlays.filterIsInstance<org.osmdroid.views.overlay.Marker>()
                .single { it.title == "Đầu tuyến" }
            val currentBus0 = busOverlayById("sim-bus-1-0-0")!!
            val currentBus1 = busOverlayById("sim-bus-1-1-0")!!

            assertSame("Polylines must NOT be rebuilt on bus ticks", initialPolyline, currentPolyline)
            assertSame("Styled markers must NOT be rebuilt on bus ticks", initialStartMarker, currentStartMarker)
            assertSame("Bus 0 Marker must be updated in-place", initialBus0, currentBus0)
            assertSame("Bus 1 Marker must be updated in-place", initialBus1, currentBus1)
            assertEquals(bus0Pos2.latitude, currentBus0.position.latitude, 1e-6)
            assertEquals(bus0Pos2.longitude, currentBus0.position.longitude, 1e-6)
            assertNotSame("Rotating bearing by 90° should update bus icon drawable", initialBus0Icon, currentBus0.icon)
        }

        // Rebuilding polylines must preserve active bus markers above styled markers and below locationMarker
        compose.runOnIdle {
            polylines = listOf(MapPolyline(listOf(start, end), MapLineRole.Return, dashed = false))
        }
        compose.runOnIdle {
            val currentBus0 = busOverlayById("sim-bus-1-0-0")!!
            val endMarker = map.overlays.filterIsInstance<org.osmdroid.views.overlay.Marker>()
                .single { it.title == "Cuối tuyến" }
            val locationMarker = map.overlays.filterIsInstance<org.osmdroid.views.overlay.Marker>()
                .single {
                    it.isEnabled &&
                        kotlin.math.abs(it.position.latitude - myLoc.latitude) < 1e-6 &&
                        kotlin.math.abs(it.position.longitude - myLoc.longitude) < 1e-6
                }
            assertTrue(map.overlays.indexOf(endMarker) < map.overlays.indexOf(currentBus0))
            assertTrue(map.overlays.indexOf(currentBus0) < map.overlays.indexOf(locationMarker))
        }

        // Removing a bus or clearing all buses cleans up map.overlays
        compose.runOnIdle {
            buses = listOf(
                MapBusMarker("sim-bus-1-1-0", bus1Pos2, bearingDegrees = 270f, direction = MapBusDirection.Return)
            )
        }
        compose.runOnIdle {
            assertEquals(null, busOverlayById("sim-bus-1-0-0"))
            assertSame(initialBus1, busOverlayById("sim-bus-1-1-0"))
        }

        compose.runOnIdle { buses = emptyList() }
        compose.runOnIdle {
            assertEquals(null, busOverlayById("sim-bus-1-0-0"))
            assertEquals(null, busOverlayById("sim-bus-1-1-0"))
        }
    }

    @Test fun darkThemeMovingBusMarkersKeepDistinctIconsAndNeverReattachStaleDirectionBusesOnRebuild() {
        val start = LatLng(10.770, 106.696)
        val end = LatLng(10.790, 106.716)
        var polylines by mutableStateOf(
            listOf(MapPolyline(listOf(start, end), MapLineRole.Outbound, dashed = false))
        )
        var buses by mutableStateOf(
            listOf(
                MapBusMarker("sim-bus-dark-0-0", start, bearingDegrees = 0f, direction = MapBusDirection.Outbound),
                MapBusMarker("sim-bus-dark-1-0", end, bearingDegrees = 180f, direction = MapBusDirection.Return)
            )
        )

        compose.setContent {
            TravelGoTheme(darkTheme = true) {
                TravelGoMap(
                    polylines = polylines,
                    busMarkers = buses,
                    offline = true
                )
            }
        }

        val map = compose.runOnIdle { findMap(compose.activity.window.decorView)!! }
        fun busIds(): Set<String> = map.overlays
            .filterIsInstance<org.osmdroid.views.overlay.Marker>()
            .mapNotNull { it.id }
            .filter { it.startsWith("sim-bus-") }
            .toSet()

        compose.runOnIdle {
            assertEquals(setOf("sim-bus-dark-0-0", "sim-bus-dark-1-0"), busIds())
            val outMarker = map.overlays.filterIsInstance<org.osmdroid.views.overlay.Marker>()
                .single { it.id == "sim-bus-dark-0-0" }
            val retMarker = map.overlays.filterIsInstance<org.osmdroid.views.overlay.Marker>()
                .single { it.id == "sim-bus-dark-1-0" }
            assertNotNull(outMarker.icon)
            assertNotNull(retMarker.icon)
            assertNotSame(outMarker.icon, retMarker.icon)
        }

        // Simultaneously rebuild polylines and switch direction buses -> stale bus IDs must be pruned during rebuild
        compose.runOnIdle {
            polylines = listOf(MapPolyline(listOf(end, start), MapLineRole.Return, dashed = false))
            buses = listOf(
                MapBusMarker("sim-bus-dark-1-0", end, bearingDegrees = 270f, direction = MapBusDirection.Return)
            )
        }
        compose.runOnIdle {
            assertEquals(setOf("sim-bus-dark-1-0"), busIds())
        }

        // Simultaneously clear polylines and buses -> zero stale bus markers remain attached
        compose.runOnIdle {
            polylines = emptyList()
            buses = emptyList()
        }
        compose.runOnIdle {
            assertEquals(emptySet<String>(), busIds())
        }
    }
}
