package com.travelgo.app.feature.map.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import com.travelgo.app.acceptance.readTestBaselineResource
import com.travelgo.app.core.baseline.AssetDataRepository
import com.travelgo.app.core.designsystem.map.MapFocusLayer
import com.travelgo.app.core.designsystem.map.MapFocusOverlay
import com.travelgo.app.core.designsystem.map.MapLineRole
import com.travelgo.app.core.designsystem.map.MapMarker
import com.travelgo.app.core.designsystem.map.MapMarkerRole
import com.travelgo.app.core.designsystem.map.MapPolyline
import com.travelgo.app.core.designsystem.map.MapViewport
import com.travelgo.app.core.designsystem.theme.TravelGoTheme
import com.travelgo.app.core.domain.SearchIndex
import com.travelgo.app.core.domain.StationIndex
import com.travelgo.app.core.model.AddressSearchState
import com.travelgo.app.core.model.GeocodePlace
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.LocationPermissionState
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.PlaceSource
import com.travelgo.app.core.model.Stop
import com.travelgo.app.feature.map.data.readStationRadius
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

class StationRadiusTest {
    @Test fun readsSavedRadiusOrFallsBackOnIoError() = runBlocking {
        val key = intPreferencesKey("searchRadiusMeters")
        assertEquals(1000, readStationRadius(flowOf(preferencesOf(key to 1000))))
        assertEquals(500, readStationRadius(flowOf(preferencesOf(key to 42))))
        assertEquals(500, readStationRadius(flow { throw IOException() }))
    }
}

@Config(sdk = [34], fontScale = 1.0f, application = Application::class)
class StationMapTest : StationChecks()

@Config(sdk = [34], fontScale = 1.3f, application = Application::class)
class StationLargeFontTest : StationChecks()

@RunWith(RobolectricTestRunner::class)
abstract class StationChecks {
    @get:Rule val compose = createComposeRule()

    @Test fun focusedStopSheetPermissionSearchExpandAndDirections() {
        val baseline = runBlocking {
            AssetDataRepository(::readTestBaselineResource).loadBaseline()
        }
        val index = StationIndex(baseline)
        val searchIdx = SearchIndex.from(data = baseline)
        val stop = index.stops.getValue(35)
        val samplePlace = GeocodePlace(
            shortName = "Ngã tư 60",
            fullAddress = "Ngã tư 60, TP.HCM",
            secondaryAddress = "TP.HCM",
            location = LatLng(10.78, 106.70),
            type = "road",
            outOfServiceArea = false
        )
        var state by mutableStateOf(
            MapUiState(
                index = index,
                radius = 500,
                searchIndex = searchIdx,
                addressSearchState = AddressSearchState.Success(listOf(samplePlace))
            )
        )
        var openedRoute = -1
        var routeSearchStop: Stop? = null
        var selectedAddress: PlacePoint? = null

        compose.setContent {
            TravelGoTheme {
                StationMap(
                    state = state,
                    onOpenSettings = {},
                    onRetryTiles = {},
                    onTileError = {},
                    onStation = {},
                    onRetry = {},
                    onSelectStop = { state = state.copy(selectedStopId = it) },
                    onRoute = { openedRoute = it },
                    onOpenRouteSearch = { routeSearchStop = it },
                    onSelectAddress = { selectedAddress = it }
                )
            }
        }

        // Chưa cấp quyền vị trí: hiện banner Chưa bật vị trí + nút Cấp quyền vị trí
        compose.onNodeWithText(LOCATION_PERMISSION_MESSAGE).assertExists()
        compose.onNodeWithText("Mở cài đặt").assertExists()
        compose.onNodeWithTag("map-grant-location").assertExists()

        // Có vị trí: bottom sheet tập trung vào 1 trạm gần nhất cùng danh sách tuyến cuộn được & nút Chỉ đường
        compose.runOnIdle {
            state = state.copy(
                permission = LocationPermissionState.Granted,
                myLocation = stop.location
            )
        }
        val services = index.services(stop.id)
        compose.onNodeWithText(stop.name).assertExists()
        compose.onNodeWithText("Cách bạn 0 m").assertExists()
        compose.onNodeWithText("Tuyến đi qua").assertExists()
        compose.onNodeWithText("Tuyến đi qua (${services.size})").assertDoesNotExist()
        compose.onNodeWithText("Cuộn xem thêm").assertDoesNotExist()
        compose.onNodeWithTag("map-sheet-drag-handle").assertDoesNotExist()
        compose.onNodeWithTag("map-toggle-all-routes").assertDoesNotExist()

        val firstService = services.first()
        compose.onNodeWithTag("map-stop-route-${firstService.route.id}").performClick()
        assertEquals(firstService.route.id, openedRoute)

        // Danh sách tuyến nằm trong 1 khung cố định (~3 tuyến) và giữ nguyên chiều cao khi cuộn
        compose.onNodeWithTag("map-stop-routes-frame").assertExists()
        val initialListHeight = compose.onNodeWithTag("map-stop-sheet-list")
            .fetchSemanticsNode().boundsInRoot.height
        val lastService = services.last()
        compose.onNodeWithTag("map-stop-sheet-list")
            .performScrollToNode(hasTestTag("map-stop-route-${lastService.route.id}"))
        compose.waitForIdle()
        val scrolledListHeight = compose.onNodeWithTag("map-stop-sheet-list")
            .fetchSemanticsNode().boundsInRoot.height
        assertEquals(initialListHeight, scrolledListHeight, 2f)
        compose.onNodeWithTag("map-stop-route-${lastService.route.id}").assertExists()

        // Nút CTA được đổi tên thành "Chỉ đường" và cố định ở cuối thẻ trạm
        compose.onNodeWithText("Chỉ đường").assertExists()
        compose.onNodeWithTag("map-find-route-cta").performClick()
        assertNotNull(routeSearchStop)
        assertEquals(stop.id, routeSearchStop!!.id)

        // Tìm trạm, tuyến và địa chỉ inline từ thanh tìm kiếm nổi phía trên (không còn nút Tìm địa chỉ OSM)
        compose.onNodeWithTag("map-search-input").performTextReplacement("60")
        compose.onNodeWithTag("map-search-results").assertExists()
        compose.onNodeWithText("Tuyến").assertExists()
        compose.onNodeWithTag("map-search-find-address").assertDoesNotExist()
        compose.onNodeWithTag("map-search-results")
            .performScrollToNode(hasTestTag("map-search-address-0"))
        compose.onNodeWithTag("map-search-address-0").performClick()
        assertEquals("Ngã tư 60", selectedAddress?.name)
        assertEquals(PlaceSource.Address, selectedAddress?.source)

        // Mất mạng: hiển thị nhãn Offline
        compose.runOnIdle {
            state = state.copy(online = false)
        }
        compose.onNodeWithText("Không tải được nền bản đồ").assertExists()
        compose.onNodeWithText("Offline").assertExists()
    }

    @Test fun focusedStopSheetCanCollapseAndHasNoFloatingSavePointButton() {
        val baseline = runBlocking {
            AssetDataRepository(::readTestBaselineResource).loadBaseline()
        }
        val index = StationIndex(baseline)
        val stop = index.stops.getValue(35)
        var savedStopIds by mutableStateOf(emptySet<Int>())
        val state = MapUiState(
            permission = LocationPermissionState.Granted,
            myLocation = stop.location,
            index = index,
            radius = 500,
            selectedStopId = stop.id
        )

        compose.setContent {
            TravelGoTheme {
                StationMap(
                    state = state.copy(savedStopIds = savedStopIds),
                    onOpenSettings = {},
                    onRetryTiles = {},
                    onTileError = {},
                    onStation = {},
                    onRetry = {},
                    onToggleSavedStop = { id ->
                        savedStopIds = if (id in savedStopIds) savedStopIds - id else savedStopIds + id
                    }
                )
            }
        }

        fun assertTransparentNoBorder(tag: String) {
            val node = compose.onNodeWithTag(tag).assertIsDisplayed().fetchSemanticsNode()
            val modifiers = node.layoutInfo.getModifierInfo()
            val borderMods = modifiers.filter {
                it.modifier.javaClass.simpleName.contains("Border", ignoreCase = true)
            }
            assertEquals("Expected $tag to have no border, got $borderMods", emptyList<Any>(), borderMods)
            val opaqueBgColors = modifiers.mapNotNull { info ->
                val mod = info.modifier
                if (mod.javaClass.simpleName == "BackgroundElement") {
                    runCatching {
                        val field = mod.javaClass.getDeclaredField("color").apply { isAccessible = true }
                        field.getLong(mod)
                    }.getOrNull()
                } else {
                    null
                }
            }.filter { it != Color.Transparent.value.toLong() }
            assertEquals(
                "Expected $tag to have transparent background (no filled circle), got $opaqueBgColors",
                emptyList<Long>(),
                opaqueBgColors
            )
        }

        // Bấm nút bookmark trên thẻ trạm lưu/bỏ lưu 1 chạm ngay lập tức và không có nền/viền bao quanh
        assertTransparentNoBorder("map-stop-bookmark")
        compose.onNodeWithTag("map-stop-bookmark").performClick()
        assertEquals(setOf(stop.id), savedStopIds)
        compose.onNodeWithTag("map-stop-bookmark").performClick()
        assertEquals(emptySet<Int>(), savedStopIds)

        // Không còn nút nổi "Lưu điểm đã chọn" và không còn nút kéo trên thẻ trạm
        compose.onNodeWithTag("map-save-picked-point").assertDoesNotExist()
        compose.onNodeWithText("Lưu điểm đã chọn").assertDoesNotExist()
        compose.onNodeWithTag("map-sheet-drag-handle").assertDoesNotExist()

        // Đang mở rộng: ấn nút định vị bản thân sẽ tự thu gọn thẻ trạm xuống thanh gọn thống nhất
        val expandedBounds = compose.onNodeWithTag("stations").fetchSemanticsNode().boundsInRoot
        compose.onNodeWithContentDescription("Về vị trí của tôi").assertIsDisplayed().performClick()
        compose.waitForIdle()
        val collapsedBounds = compose.onNodeWithTag("stations").fetchSemanticsNode().boundsInRoot
        assert(collapsedBounds.top > expandedBounds.top) {
            "Expected collapsed sheet top (${collapsedBounds.top}) to move down below expanded top (${expandedBounds.top})"
        }
        compose.onNodeWithTag("map-stop-collapsed-bar").assertIsDisplayed()
        compose.onNodeWithText("Tuyến đi qua").assertDoesNotExist()
        assertTransparentNoBorder("map-stop-collapsed-bookmark")

        // Ấn lại thanh gọn để mở rộng lại thẻ trạm
        compose.onNodeWithTag("map-stop-collapsed-bar").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Tuyến đi qua").assertExists()
    }

    @Test fun stationCardFloatsAboveBottomLocateButtonTopRightAndNoOsmBadge() {
        val baseline = runBlocking {
            AssetDataRepository(::readTestBaselineResource).loadBaseline()
        }
        val index = StationIndex(baseline)
        val stop = index.stops.getValue(35)
        val state = MapUiState(
            permission = LocationPermissionState.Granted,
            myLocation = stop.location,
            index = index,
            radius = 500,
            selectedStopId = stop.id
        )

        compose.setContent {
            TravelGoTheme {
                Box(
                    modifier = Modifier
                        .size(width = 360.dp, height = 720.dp)
                        .testTag("map-viewport")
                ) {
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
        }

        val viewport = compose.onNodeWithTag("map-viewport").fetchSemanticsNode().boundsInRoot
        val expandedCard = compose.onNodeWithTag("stations").fetchSemanticsNode().boundsInRoot
        val searchInput = compose.onNodeWithTag("map-search-input").fetchSemanticsNode().boundsInRoot
        val locateButton = compose.onNodeWithContentDescription("Về vị trí của tôi")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot

        // 1. Thẻ trạm lơ lửng: có khoảng hở hai bên và khoảng hở phía dưới so với đáy (thanh điều hướng)
        assert(expandedCard.left > viewport.left + 4f) {
            "Expected floating card left inset (> ${viewport.left + 4f}), got ${expandedCard.left}"
        }
        assert(expandedCard.right < viewport.right - 4f) {
            "Expected floating card right inset (< ${viewport.right - 4f}), got ${expandedCard.right}"
        }
        assert(expandedCard.bottom < viewport.bottom - 4f) {
            "Expected floating card bottom gap above navigation (< ${viewport.bottom - 4f}), got ${expandedCard.bottom}"
        }

        // 2. Nút định vị bản thân ở góc trên bên phải ngay dưới thanh tìm kiếm
        assert(locateButton.top >= searchInput.bottom) {
            "Expected locate button top (${locateButton.top}) below search input bottom (${searchInput.bottom})"
        }
        assert(locateButton.top < viewport.top + viewport.height * 0.30f) {
            "Expected locate button near top-right (< ${viewport.top + viewport.height * 0.30f}), got top=${locateButton.top}"
        }
        assert(locateButton.right > viewport.left + viewport.width * 0.75f) {
            "Expected locate button aligned to right edge, got right=${locateButton.right} in viewport width=${viewport.width}"
        }

        // 3. Không còn badge OpenStreetMap contributors và nút kéo trên thẻ trạm
        compose.onNodeWithText("© OpenStreetMap contributors").assertDoesNotExist()
        compose.onNodeWithTag("map-sheet-drag-handle").assertDoesNotExist()

        // 4. Khi ấn nút định vị bản thân, thẻ trạm tự thu gọn và vẫn lơ lửng phía trên thanh điều hướng
        compose.onNodeWithContentDescription("Về vị trí của tôi").performClick()
        compose.waitForIdle()
        val collapsedCard = compose.onNodeWithTag("stations").fetchSemanticsNode().boundsInRoot
        assert(collapsedCard.top > expandedCard.top) {
            "Expected locating to collapse floating card"
        }
        assert(collapsedCard.left > viewport.left + 4f) {
            "Expected collapsed floating card left inset, got ${collapsedCard.left}"
        }
        assert(collapsedCard.right < viewport.right - 4f) {
            "Expected collapsed floating card right inset, got ${collapsedCard.right}"
        }
        assert(collapsedCard.bottom < viewport.bottom - 4f) {
            "Expected collapsed floating card bottom gap above navigation, got ${collapsedCard.bottom}"
        }
    }

    @Test fun mapSearchCapsDisplayedRoutesAndStopsAndHidesFindAddressButton() {
        val baseline = runBlocking {
            AssetDataRepository(::readTestBaselineResource).loadBaseline()
        }
        val index = StationIndex(baseline)
        val searchIdx = SearchIndex.from(data = baseline)
        val state = MapUiState(
            index = index,
            radius = 500,
            searchIndex = searchIdx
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

        // "chợ" khớp rất nhiều tuyến và trạm trong dữ liệu thật
        compose.onNodeWithTag("map-search-input").performTextReplacement("chợ")
        compose.onNodeWithTag("map-search-results").assertExists()
        compose.onNodeWithTag("map-search-find-address").assertDoesNotExist()

        val allRoutes = searchIdx.search("chợ").routes
        val allStops = index.search("chợ").orEmpty()
        assert(allRoutes.size > 3) { "Precondition: query 'chợ' matches > 3 routes" }
        assert(allStops.size > 3) { "Precondition: query 'chợ' matches > 3 stops" }

        // Chỉ hiển thị tối đa 3 tuyến và 3 trạm gần chính xác nhất
        compose.onNodeWithTag("map-search-route-${allRoutes[0].routeId}").assertExists()
        compose.onNodeWithTag("map-search-route-${allRoutes[3].routeId}").assertDoesNotExist()
        compose.onNodeWithTag("map-search-results")
            .performScrollToNode(hasTestTag("map-search-stop-${allStops[0].id}"))
        compose.onNodeWithTag("map-search-stop-${allStops[0].id}").assertExists()
        compose.onNodeWithTag("map-search-stop-${allStops[3].id}").assertDoesNotExist()
    }

    @Test fun mapSearchItemsUseCardWhiteSurfaceInsteadOfGreenSurfaceBackground() {
        val baseline = runBlocking {
            AssetDataRepository(::readTestBaselineResource).loadBaseline()
        }
        val index = StationIndex(baseline)
        val searchIdx = SearchIndex.from(data = baseline)
        val samplePlace = GeocodePlace(
            shortName = "Chợ Bến Thành",
            fullAddress = "Chợ Bến Thành, Quận 1, TP.HCM",
            secondaryAddress = "Quận 1, TP.HCM",
            location = LatLng(10.7725, 106.6980),
            type = "market",
            outOfServiceArea = false
        )
        val state = MapUiState(
            index = index,
            radius = 500,
            searchIndex = searchIdx,
            addressSearchState = AddressSearchState.Success(listOf(samplePlace))
        )

        compose.setContent {
            TravelGoTheme(darkTheme = false) {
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

        compose.onNodeWithTag("map-search-input").performTextReplacement("chợ")
        val allRoutes = searchIdx.search("chợ").routes
        val allStops = index.search("chợ").orEmpty()
        val greenSurface = com.travelgo.app.core.designsystem.theme.TravelGoLightColorScheme.surface

        fun assertNoGreenBackground(tag: String) {
            compose.onNodeWithTag("map-search-results").performScrollToNode(hasTestTag(tag))
            val node = compose.onNodeWithTag(tag).fetchSemanticsNode()
            val bgColors = node.layoutInfo.getModifierInfo().mapNotNull { info ->
                val mod = info.modifier
                if (mod.javaClass.simpleName == "BackgroundElement") {
                    runCatching {
                        val field = mod.javaClass.getDeclaredField("color").apply { isAccessible = true }
                        field.getLong(mod)
                    }.getOrNull()
                } else {
                    null
                }
            }
            assert(bgColors.none { it == greenSurface.value.toLong() }) {
                "Expected $tag to not paint green surface background (${greenSurface.value}), got $bgColors"
            }
        }

        assertNoGreenBackground("map-search-route-${allRoutes.first().routeId}")
        assertNoGreenBackground("map-search-stop-${allStops.first().id}")
        assertNoGreenBackground("map-search-address-0")
    }

    @Test fun focusOverlayShowsFloatingCardWithCloseActionRestoringStationSheet() {
        val baseline = runBlocking {
            AssetDataRepository(::readTestBaselineResource).loadBaseline()
        }
        val index = StationIndex(baseline)
        val stop = index.stops.getValue(35)
        val overlay = MapFocusOverlay(
            title = "Tuyến 01 · Chiều đi",
            subtitle = "Bến Thành - Chợ Lớn",
            polylines = listOf(
                MapPolyline(
                    points = listOf(stop.location, LatLng(10.751, 106.651)),
                    role = MapLineRole.Primary
                )
            ),
            markers = listOf(
                MapMarker(stop.location, MapMarkerRole.Secondary, stop.name),
                MapMarker(LatLng(10.751, 106.651), MapMarkerRole.Neutral, "Chợ Lớn")
            ),
            cameraPoints = listOf(stop.location, LatLng(10.751, 106.651))
        )
        var state by mutableStateOf(
            MapUiState(
                permission = LocationPermissionState.Granted,
                myLocation = stop.location,
                index = index,
                radius = 500,
                selectedStopId = stop.id,
                focusOverlay = overlay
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
                    onClearFocusOverlay = { state = state.copy(focusOverlay = null) }
                )
            }
        }

        compose.onNodeWithTag("map-focus-overlay-card").assertIsDisplayed()
        compose.onNodeWithText("Tuyến 01 · Chiều đi").assertIsDisplayed()
        compose.onNodeWithText("Bến Thành - Chợ Lớn").assertIsDisplayed()
        compose.onNodeWithText("Tuyến đi qua").assertDoesNotExist()

        compose.onNodeWithTag("map-clear-focus-overlay").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("map-focus-overlay-card").assertDoesNotExist()
        compose.onNodeWithText("Tuyến đi qua").assertExists()
    }

    @Test fun stationDetailOmitsRouteCountNextToHeaderAndPlacesFindRouteAboveRoutes() {
        val baseline = runBlocking {
            AssetDataRepository(::readTestBaselineResource).loadBaseline()
        }
        val index = StationIndex(baseline)
        val stop = index.stops.getValue(35)
        val services = index.services(stop.id)
        var pickedStop: Stop? = null

        compose.setContent {
            TravelGoTheme {
                StationDetailScreen(
                    id = stop.id,
                    state = MapUiState(index = index),
                    onRetry = {},
                    onBack = {},
                    onRoute = {},
                    onFindRouteToStop = { pickedStop = it }
                )
            }
        }

        val findRouteBounds = compose.onNodeWithTag("station-detail-find-route")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val routesHeaderBounds = compose.onNodeWithText("Tuyến đi qua")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        assert(findRouteBounds.bottom <= routesHeaderBounds.top) {
            "Expected 'Tìm đường' button (bottom=${findRouteBounds.bottom}) above 'Tuyến đi qua' header (top=${routesHeaderBounds.top})"
        }
        compose.onNodeWithText("Tuyến đi qua (${services.size})").assertDoesNotExist()

        compose.onNodeWithTag("station-detail-find-route").performClick()
        assertEquals(stop.id, pickedStop?.id)
    }

    @Test fun viewportShowsAllStopsInBoundsWhenZoomedInAndHidesWhenZoomedOut() {
        val baseline = runBlocking {
            AssetDataRepository(::readTestBaselineResource).loadBaseline()
        }
        val stops = baseline.stops
        // Khung quận 1 trung tâm có hơn 40 trạm
        val downtownZoomedIn = MapViewport(
            north = 10.782,
            south = 10.766,
            east = 106.708,
            west = 106.688,
            zoom = 15.5
        )
        val visible = resolveVisibleMapStops(
            stops = stops,
            viewport = downtownZoomedIn,
            fallbackAnchor = null,
            focusedStop = null
        )
        val expectedInside = stops.filter { downtownZoomedIn.padded(0.12).contains(it.location) }
        assert(expectedInside.size > 25) {
            "Precondition: downtown viewport should contain > 25 stops, got ${expectedInside.size}"
        }
        assertEquals(expectedInside.map { it.id }.toSet(), visible.map { it.id }.toSet())

        // Khi zoom xa dưới ngưỡng MAP_STOPS_MIN_ZOOM thì ẩn hết trạm không chọn để tránh lag
        val zoomedOut = downtownZoomedIn.copy(zoom = MAP_STOPS_MIN_ZOOM - 0.5)
        val hiddenNoFocus = resolveVisibleMapStops(
            stops = stops,
            viewport = zoomedOut,
            fallbackAnchor = null,
            focusedStop = null
        )
        assertEquals(emptyList<Stop>(), hiddenNoFocus)

        val focused = stops.first()
        val hiddenWithFocus = resolveVisibleMapStops(
            stops = stops,
            viewport = zoomedOut,
            fallbackAnchor = null,
            focusedStop = focused
        )
        assertEquals(listOf(focused.id), hiddenWithFocus.map { it.id })
    }

    @Test fun focusOverlayDirectionSelectorPillsHaveEvenSymmetricPaddingOnAllSides() {
        val baseline = runBlocking {
            AssetDataRepository(::readTestBaselineResource).loadBaseline()
        }
        val index = StationIndex(baseline)
        val stop = index.stops.getValue(35)
        val overlay = MapFocusOverlay(
            title = "Tuyến 01",
            subtitle = "Bến Thành - Chợ Lớn",
            layers = listOf(
                MapFocusLayer(id = "direction-0", label = "Chiều đi", indicatorRole = MapLineRole.Outbound),
                MapFocusLayer(id = "direction-1", label = "Chiều về", indicatorRole = MapLineRole.Return),
                MapFocusLayer(id = "direction-both", label = "Cả 2", indicatorRole = null)
            ),
            activeLayerIndex = 2
        )

        compose.setContent {
            TravelGoTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 720.dp)) {
                    StationMap(
                        state = MapUiState(
                            permission = LocationPermissionState.Granted,
                            myLocation = stop.location,
                            index = index,
                            radius = 500,
                            focusOverlay = overlay
                        ),
                        onOpenSettings = {},
                        onRetryTiles = {},
                        onTileError = {},
                        onStation = {},
                        onRetry = {}
                    )
                }
            }
        }

        val track = compose.onNodeWithTag("map-focus-layer-selector")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val pill0 = compose.onNodeWithTag("map-focus-layer-0")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val pill1 = compose.onNodeWithTag("map-focus-layer-1")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val pill2 = compose.onNodeWithTag("map-focus-layer-2")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot

        val leftGap = pill0.left - track.left
        val rightGap = track.right - pill2.right
        val topGap = pill2.top - track.top
        val bottomGap = track.bottom - pill2.bottom

        assertEquals("Expected equal left and right inset in selector track", leftGap, rightGap, 2f)
        assertEquals("Expected equal top and left inset for concentric pill", leftGap, topGap, 2f)
        assertEquals("Expected equal top and bottom inset in selector track", topGap, bottomGap, 2f)
        assertEquals("Expected equal widths across 3 pills (0 vs 1)", pill0.width, pill1.width, 2f)
        assertEquals("Expected equal widths across 3 pills (1 vs 2)", pill1.width, pill2.width, 2f)
    }
}
