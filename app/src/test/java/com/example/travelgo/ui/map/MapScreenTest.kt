package com.example.travelgo.ui.map

import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.example.travelgo.domain.LocationPermissionState
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.ui.components.MapMode
import com.example.travelgo.ui.components.TravelGoMap
import com.example.travelgo.ui.theme.TravelGoTheme
import com.example.travelgo.ui.stations.StationMap
import com.example.travelgo.ui.stations.StationsState
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(sdk = [34], fontScale = 1.0f)
class MapScreenTest : MapScreenChecks()
@Config(sdk = [34], fontScale = 1.3f)
class MapScreenLargeFontTest : MapScreenChecks()
@Config(sdk = [26], fontScale = 1.0f)
class MapScreenApi26Test : MapScreenChecks()
@Config(sdk = [26], fontScale = 1.3f)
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
                    onTap = {},
                    onOpenSettings = { settings++ },
                    onRetryTiles = {},
                    onTileError = {},
                    onStation = {},
                    data = StationsState(),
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
                MapScreen(state.value, onRetryTiles = { retries++ },
                    mapContent = { modifier, _ ->
                        Box(modifier) { Text("© OpenStreetMap contributors") }
                    })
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
        compose.onNodeWithText("© OpenStreetMap contributors").assertIsDisplayed()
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
        compose.setContent { TravelGoTheme { MapRoute() } }
        compose.runOnIdle {
            shadowManager.setProviderEnabled(android.location.LocationManager.GPS_PROVIDER, true)
            shadowManager.simulateLocation(android.location.Location(android.location.LocationManager.GPS_PROVIDER).apply {
                latitude = 10.7769
                longitude = 106.7009
                time = System.currentTimeMillis()
                elapsedRealtimeNanos = android.os.SystemClock.elapsedRealtimeNanos()
            })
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
        compose.onNodeWithText("© OpenStreetMap contributors").assertIsDisplayed()
    }

    @Test fun previewLocksDragAndStillShowsAttribution() {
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
        compose.onNodeWithText("© OpenStreetMap contributors").assertIsDisplayed()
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
                        com.example.travelgo.ui.components.MapPolyline(
                            listOf(origin, board),
                            com.example.travelgo.ui.components.MapLineRole.Walking,
                            dashed = true
                        ),
                        com.example.travelgo.ui.components.MapPolyline(
                            listOf(board, alight),
                            com.example.travelgo.ui.components.MapLineRole.Primary,
                            dashed = false
                        )
                    ),
                    styledMarkers = listOf(
                        com.example.travelgo.ui.components.MapMarker(origin, com.example.travelgo.ui.components.MapMarkerRole.Secondary, "Điểm đi"),
                        com.example.travelgo.ui.components.MapMarker(board, com.example.travelgo.ui.components.MapMarkerRole.Primary, "Trạm lên"),
                        com.example.travelgo.ui.components.MapMarker(alight, com.example.travelgo.ui.components.MapMarkerRole.Error, "Trạm xuống")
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
            // 2 bus stops + 1 location marker
            assertEquals(3, markers.size)
            val unselectedStopIcon = markers.first().icon!!
            val locationIcon = markers.first { it.position.latitude == myLoc.latitude }.icon!!
            val selectedStopIcon = markers.last().icon!!

            // Bus stop pins are teardrop pins (taller than wide), clearly distinct from circular GPS halo puck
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
        val baseline = kotlinx.coroutines.runBlocking {
            com.example.travelgo.data.source.asset.AssetDataRepository {
                java.io.File("src/main/assets/baseline", it).readBytes()
            }.loadBaseline()
        }
        val index = com.example.travelgo.domain.StationIndex(baseline)
        val stop = index.stops.getValue(35)
        val myLoc = LatLng(stop.location.latitude + 0.002, stop.location.longitude + 0.002)
        var stations by mutableStateOf(StationsState(index = index, radius = 500, selectedStopId = stop.id))
        var mapTapForwarded = 0

        compose.setContent {
            TravelGoTheme {
                StationMap(
                    state = MapUiState(
                        permission = LocationPermissionState.Granted,
                        myLocation = myLoc,
                        online = false
                    ),
                    onTap = { mapTapForwarded++ },
                    onOpenSettings = {},
                    onRetryTiles = {},
                    onTileError = {},
                    onStation = {},
                    data = stations,
                    onRetry = {},
                    onSelectStop = { stations = stations.copy(selectedStopId = it) }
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

            // Không tạo thêm ghim khi chạm vào khoảng trống trên bản đồ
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
            assertEquals(0, mapTapForwarded)
        }
    }
}
