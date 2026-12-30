package com.travelgo.app.feature.map.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import com.travelgo.app.acceptance.readTestBaselineResource
import com.travelgo.app.core.baseline.AssetDataRepository
import com.travelgo.app.core.designsystem.theme.TravelGoTheme
import com.travelgo.app.core.domain.SearchIndex
import com.travelgo.app.core.domain.StationIndex
import com.travelgo.app.core.model.LocationPermissionState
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
        var state by mutableStateOf(
            MapUiState(
                index = index,
                radius = 500,
                searchIndex = searchIdx
            )
        )
        var openedRoute = -1
        var routeSearchStop: Stop? = null
        var searchedAddress = ""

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
                    onFindAddress = { searchedAddress = it }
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
        compose.onNodeWithText("Tuyến đi qua (${services.size})").assertExists()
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

        // Tìm trạm, tuyến và địa chỉ từ thanh tìm kiếm nổi phía trên
        compose.onNodeWithTag("map-search-input").performTextReplacement("60")
        compose.onNodeWithTag("map-search-results").assertExists()
        compose.onNodeWithText("Tuyến").assertExists()
        compose.onNodeWithTag("map-search-results")
            .performScrollToNode(hasTestTag("map-search-find-address"))
        compose.onNodeWithTag("map-search-find-address").performClick()
        assertEquals("60", searchedAddress)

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
                    state = state,
                    onOpenSettings = {},
                    onRetryTiles = {},
                    onTileError = {},
                    onStation = {},
                    onRetry = {}
                )
            }
        }

        // Không còn nút nổi "Lưu điểm đã chọn" vì thẻ trạm đã có nút lưu
        compose.onNodeWithTag("map-save-picked-point").assertDoesNotExist()
        compose.onNodeWithText("Lưu điểm đã chọn").assertDoesNotExist()

        // Đang mở rộng: có nút kéo/thu gọn và có thể thu nhỏ sheet xuống thanh gọn thống nhất
        val expandedBounds = compose.onNodeWithTag("stations").fetchSemanticsNode().boundsInRoot
        compose.onNodeWithTag("map-sheet-drag-handle").assertExists().performClick()
        compose.waitForIdle()
        val collapsedBounds = compose.onNodeWithTag("stations").fetchSemanticsNode().boundsInRoot
        assert(collapsedBounds.top > expandedBounds.top) {
            "Expected collapsed sheet top (${collapsedBounds.top}) to move down below expanded top (${expandedBounds.top})"
        }
        compose.onNodeWithTag("map-stop-collapsed-bar").assertIsDisplayed()
        compose.onNodeWithText("Tuyến đi qua (${index.services(stop.id).size})").assertDoesNotExist()
    }
}
