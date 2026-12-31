package com.travelgo.app.feature.home.ui

import android.app.Application
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.activity.ComponentActivity
import com.travelgo.app.core.designsystem.theme.TravelGoTheme
import com.travelgo.app.core.domain.GroupedSearchResults
import com.travelgo.app.core.domain.SearchResult
import com.travelgo.app.core.model.AddressSearchState
import com.travelgo.app.core.model.GeocodePlace
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.PlaceSource
import com.travelgo.app.core.model.SearchHistoryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.osmdroid.views.MapView
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(sdk = [34], fontScale = 1.0f, application = Application::class)
class HomeScreenTest : HomeScreenChecks()

@Config(sdk = [34], fontScale = 1.3f, application = Application::class)
class HomeScreenLargeFontTest : HomeScreenChecks()

@RunWith(RobolectricTestRunner::class)
abstract class HomeScreenChecks {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun findMap(view: View): MapView? {
        if (view is MapView) return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                findMap(view.getChildAt(index))?.let { return it }
            }
        }
        return null
    }

    @Test fun previewAndNearbyShortcutOpenMapTab() {
        var openMapClicks = 0
        compose.setContent {
            TravelGoTheme {
                HomeScreen(
                    state = HomeUiState(initializing = false),
                    onOpenMapTab = { openMapClicks++ },
                    onOpenRouteSearch = {},
                    onOpenFavorites = {},
                    onTileError = {}
                )
            }
        }
        compose.onNodeWithTag("home-hero-banner").assertIsDisplayed()
        compose.onNodeWithText("TRAVELGO").assertIsDisplayed()
        compose.onNodeWithText("XE BUÝT THÔNG MINH TP.HCM").assertIsDisplayed()
        compose.onNodeWithText("Hôm nay bạn đi đâu?").assertIsDisplayed()
        val bannerWidth = compose.onNodeWithTag("home-hero-banner").fetchSemanticsNode().boundsInRoot.width
        val sloganWidth = compose.onNodeWithTag("home-hero-slogan").fetchSemanticsNode().boundsInRoot.width
        assertTrue(
            "Expected slogan pill ($sloganWidth) to hug its text rather than stretching full banner width ($bannerWidth)",
            sloganWidth < bannerWidth * 0.85f
        )
        compose.onNodeWithTag("home-overview-list")
            .performScrollToNode(hasTestTag("home-map-preview"))
        compose.onNodeWithTag("home-map-preview").assertHeightIsEqualTo(200.dp)
        compose.onNodeWithText("© OpenStreetMap contributors").assertDoesNotExist()
        compose.onNodeWithTag("home-map-preview").performTouchInput { click(center) }
        assertEquals(1, openMapClicks)
        compose.onNodeWithTag("home-overview-list")
            .performScrollToNode(hasTestTag("home-nearby-shortcut"))
        compose.onNodeWithTag("home-nearby-shortcut").performClick()
        assertEquals(2, openMapClicks)
    }

    @Test fun homeMapPreviewShowsMyLocationAndNearbyStopMarkers() {
        val myLoc = LatLng(10.772, 106.698)
        val stopPoint = LatLng(10.773, 106.699)
        compose.setContent {
            TravelGoTheme {
                HomeScreen(
                    state = HomeUiState(
                        initializing = false,
                        location = myLoc,
                        previewStopPoints = listOf(stopPoint)
                    ),
                    onOpenMapTab = {},
                    onOpenRouteSearch = {},
                    onOpenFavorites = {},
                    onTileError = {}
                )
            }
        }
        compose.runOnIdle {
            val map = findMap(compose.activity.window.decorView)!!
            val enabledMarkers = map.overlays
                .filterIsInstance<org.osmdroid.views.overlay.Marker>()
                .filter { it.isEnabled }
            assertTrue(
                "Expected Home preview map to show user GPS marker at $myLoc, got ${enabledMarkers.size} markers",
                enabledMarkers.any {
                    kotlin.math.abs(it.position.latitude - myLoc.latitude) < 1e-4 &&
                        kotlin.math.abs(it.position.longitude - myLoc.longitude) < 1e-4
                }
            )
            assertTrue(
                "Expected Home preview map to show bus stop marker at $stopPoint",
                enabledMarkers.any {
                    kotlin.math.abs(it.position.latitude - stopPoint.latitude) < 1e-4 &&
                        kotlin.math.abs(it.position.longitude - stopPoint.longitude) < 1e-4
                }
            )
        }
    }

    @Test fun swipeFromPreviewScrollsToRecentSection() {
        compose.setContent {
            TravelGoTheme {
                Box(Modifier.height(350.dp)) {
                    HomeScreen(
                        state = HomeUiState(
                            initializing = false,
                            savedStops = listOf(
                                HomeSavedStop(
                                    stationId = 35,
                                    name = "Công trường Quách Thị Trang",
                                    address = "Quận 1",
                                    routeNumbers = listOf("01", "19", "53", "152")
                                )
                            )
                        ),
                        onOpenMapTab = {},
                        onOpenRouteSearch = {},
                        onOpenFavorites = {},
                        onTileError = {}
                    )
                }
            }
        }
        compose.onNodeWithTag("home-overview-list")
            .performScrollToNode(hasTestTag("home-map-preview"))
        compose.onNodeWithTag("home-map-preview").performTouchInput {
            swipe(Offset(center.x, center.y + 40f), Offset(center.x, center.y - 180f))
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("home-recent-stop-35"))
        compose.onNodeWithText("Gần đây").assertIsDisplayed()
        compose.onNodeWithText("Công trường Quách Thị Trang").assertIsDisplayed()
        compose.onNodeWithTag("home-nearest-stop").assertDoesNotExist()
    }

    @Test fun tileErrorKeepsShortcutsWithoutOsmBadge() {
        compose.setContent {
            TravelGoTheme {
                HomeScreen(HomeUiState(initializing = false, tileError = true), {}, {}, {}, {})
            }
        }
        compose.onNodeWithText("Không tải được bản đồ.").assertIsDisplayed()
        compose.onNodeWithText("© OpenStreetMap contributors").assertDoesNotExist()
        compose.onNodeWithTag("home-nearby-shortcut").assertIsDisplayed()
    }

    @Test fun recentSectionShowsHistorySavedStopsAndSavedRoutesWhenPresent() {
        val history = listOf(
            SearchHistoryEntry(
                id = 5L,
                originName = "Chợ Bến Thành",
                originLat = 10.772,
                originLng = 106.698,
                destinationName = "Suối Tiên",
                destinationLat = 10.866,
                destinationLng = 106.803,
                searchedAtMillis = 1000L
            )
        )
        val savedStops = listOf(
            HomeSavedStop(35, "Bến xe buýt Sài Gòn", "Quận 1", listOf("01", "19"))
        )
        val savedRoutes = listOf(
            HomeSavedRoute(19, "19", "Bến Thành - ĐH Quốc Gia", 7000)
        )
        var openedHistory: SearchHistoryEntry? = null
        var openedStation = -1
        var openedRoute = -1

        compose.setContent {
            TravelGoTheme {
                HomeScreen(
                    state = HomeUiState(
                        initializing = false,
                        recentSearches = history,
                        savedStops = savedStops,
                        savedRoutes = savedRoutes
                    ),
                    onOpenMapTab = {},
                    onOpenRouteSearch = {},
                    onOpenFavorites = {},
                    onTileError = {},
                    onOpenRecentSearch = { openedHistory = it },
                    onOpenStation = { openedStation = it },
                    onOpenRoute = { openedRoute = it }
                )
            }
        }

        compose.onNodeWithText("Lộ trình quen thuộc").assertDoesNotExist()
        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("home-recent-section"))
        compose.onNodeWithText("Gần đây").assertIsDisplayed()

        // Mỗi nhóm trong Gần đây đều có header riêng theo thứ tự: Lịch sử -> Tuyến -> Trạm
        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("home-recent-header-history"))
        compose.onNodeWithTag("home-recent-header-history").assertIsDisplayed()
        compose.onNodeWithText("Lịch sử").assertIsDisplayed()
        val historyHeaderTop = compose.onNodeWithTag("home-recent-header-history")
            .fetchSemanticsNode().boundsInRoot.top

        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("home-recent-search-5"))
        compose.onNodeWithTag("home-recent-search-5").assertIsDisplayed().performClick()
        assertEquals(5L, openedHistory?.id)

        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("home-recent-header-routes"))
        compose.onNodeWithTag("home-recent-header-routes").assertIsDisplayed()
        val routesHeaderTop = compose.onNodeWithTag("home-recent-header-routes")
            .fetchSemanticsNode().boundsInRoot.top

        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("home-recent-route-19"))
        compose.onNodeWithTag("home-recent-route-19").assertIsDisplayed().performClick()
        assertEquals(19, openedRoute)

        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("home-recent-header-stops"))
        compose.onNodeWithTag("home-recent-header-stops").assertIsDisplayed()
        val stopsHeaderTop = compose.onNodeWithTag("home-recent-header-stops")
            .fetchSemanticsNode().boundsInRoot.top

        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("home-recent-stop-35"))
        compose.onNodeWithTag("home-recent-stop-35").assertIsDisplayed().performClick()
        assertEquals(35, openedStation)

        assertTrue(
            "Expected headers in order Lịch sử < Tuyến < Trạm",
            historyHeaderTop < routesHeaderTop && routesHeaderTop < stopsHeaderTop
        )
    }

    @Test fun recentHeaderAlwaysShownAndEmptyOmitsNearestStopCard() {
        compose.setContent {
            TravelGoTheme {
                HomeScreen(
                    state = HomeUiState(
                        initializing = false,
                        nearestStop = HomeNearestStop(
                            stationId = 35,
                            name = "Công trường Quách Thị Trang",
                            distanceMeters = 140.0,
                            routeNumbers = listOf("01", "19")
                        )
                    ),
                    onOpenMapTab = {},
                    onOpenRouteSearch = {},
                    onOpenFavorites = {},
                    onTileError = {}
                )
            }
        }

        compose.onNodeWithText("Lộ trình quen thuộc").assertDoesNotExist()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Gần đây"))
        compose.onNodeWithText("Gần đây").assertIsDisplayed()
        compose.onNodeWithTag("home-recent-searches").assertDoesNotExist()
        compose.onNodeWithTag("home-recent-stops").assertDoesNotExist()
        compose.onNodeWithTag("home-recent-routes").assertDoesNotExist()
        compose.onNodeWithTag("home-recent-header-history").assertDoesNotExist()
        compose.onNodeWithTag("home-recent-header-routes").assertDoesNotExist()
        compose.onNodeWithTag("home-recent-header-stops").assertDoesNotExist()
        compose.onNodeWithTag("home-nearest-stop").assertDoesNotExist()
        compose.onNodeWithText("Công trường Quách Thị Trang").assertDoesNotExist()
    }

    @Test fun shortQueryOmitsTwoCharHintLocalGroupsAndOsmButton() {
        compose.setContent {
            TravelGoTheme {
                HomeScreen(
                    state = HomeUiState(
                        initializing = false,
                        searchQuery = "b",
                        searchState = UnifiedSearchUiState.ShortQuery("b")
                    ),
                    onOpenMapTab = {},
                    onOpenRouteSearch = {},
                    onOpenFavorites = {},
                    onTileError = {}
                )
            }
        }

        compose.onNodeWithText("Nhập ít nhất 2 ký tự", substring = true).assertDoesNotExist()
        compose.onNodeWithTag("home-map-preview").assertDoesNotExist()
        compose.onNodeWithTag("search-group-Tuyến").assertDoesNotExist()
        compose.onNodeWithTag("search-group-Trạm").assertDoesNotExist()
        compose.onNodeWithTag("search-find-address").assertDoesNotExist()
    }

    @Test fun emptyStateShowsMessageWithoutOsmButtonAndShowsInlineAddressesWhenAvailable() {
        val addressPlace = GeocodePlace(
            shortName = "Landmark 81",
            fullAddress = "Landmark 81, Bình Thạnh, TP.HCM",
            secondaryAddress = "Bình Thạnh, TP.HCM",
            location = LatLng(10.7950, 106.7218),
            type = "building",
            outOfServiceArea = false
        )
        var pickedAddress: PlacePoint? = null
        compose.setContent {
            TravelGoTheme {
                HomeScreen(
                    state = HomeUiState(
                        initializing = false,
                        searchQuery = "Landmark 81",
                        searchState = UnifiedSearchUiState.Empty("Landmark 81"),
                        addressSearchState = AddressSearchState.Success(listOf(addressPlace))
                    ),
                    onOpenMapTab = {},
                    onOpenRouteSearch = {},
                    onOpenFavorites = {},
                    onTileError = {},
                    onSelectAddress = { pickedAddress = it }
                )
            }
        }
        compose.onNodeWithText("Không tìm thấy kết quả cho \"Landmark 81\".").assertDoesNotExist()
        compose.onNodeWithTag("search-find-address").assertDoesNotExist()
        compose.onNodeWithTag("search-group-Địa chỉ").assertIsDisplayed()
        compose.onNodeWithTag("search-address-0").assertIsDisplayed().performClick()
        assertEquals("Landmark 81", pickedAddress?.name)
        assertEquals(PlaceSource.Address, pickedAddress?.source)
    }

    @Test fun emptyLocalAndEmptyAddressShowsEmptyMessageWithoutOsmButton() {
        compose.setContent {
            TravelGoTheme {
                HomeScreen(
                    state = HomeUiState(
                        initializing = false,
                        searchQuery = "xyz",
                        searchState = UnifiedSearchUiState.Empty("xyz"),
                        addressSearchState = AddressSearchState.Empty
                    ),
                    onOpenMapTab = {},
                    onOpenRouteSearch = {},
                    onOpenFavorites = {},
                    onTileError = {}
                )
            }
        }
        compose.onNodeWithText("Không tìm thấy kết quả cho \"xyz\".").assertIsDisplayed()
        compose.onNodeWithTag("search-find-address").assertDoesNotExist()
    }

    @Test fun errorStateAllowsRetryAndStillShowsInlineAddressesWithoutOsmButton() {
        var retried = false
        var pickedAddress: PlacePoint? = null
        val addressPlace = GeocodePlace(
            shortName = "Chợ Bến Thành",
            fullAddress = "Chợ Bến Thành, Quận 1, TP.HCM",
            secondaryAddress = "Quận 1, TP.HCM",
            location = LatLng(10.7725, 106.6980),
            type = "market",
            outOfServiceArea = false
        )
        compose.setContent {
            TravelGoTheme {
                HomeScreen(
                    state = HomeUiState(
                        initializing = false,
                        searchQuery = "ben thanh",
                        searchState = UnifiedSearchUiState.Error("ben thanh"),
                        addressSearchState = AddressSearchState.Success(listOf(addressPlace)),
                        baselineError = true
                    ),
                    onOpenMapTab = {},
                    onOpenRouteSearch = {},
                    onOpenFavorites = {},
                    onTileError = {},
                    onRetrySearch = { retried = true },
                    onSelectAddress = { pickedAddress = it }
                )
            }
        }
        compose.onNodeWithText("Không tải được dữ liệu tuyến và trạm.").assertIsDisplayed()
        compose.onNodeWithText("Thử lại").performClick()
        compose.onNodeWithTag("search-find-address").assertDoesNotExist()
        compose.onNodeWithTag("search-address-0").assertIsDisplayed().performClick()
        assertTrue(retried)
        assertEquals("Chợ Bến Thành", pickedAddress?.name)
    }

    @Test fun groupedResultsNavigateAndOpenFavoriteRoleSheet() {
        val routes = listOf(
            SearchResult.RouteResult(1, "01", "Bến Thành - Chợ Lớn", "Bến Thành → Chợ Lớn")
        )
        val stops = listOf(
            SearchResult.StopResult(10, "Chợ Bến Thành", "Quận 1")
        )
        val favorites = listOf(
            SearchResult.FavoriteResult(99L, "Cà phê Bến Thành", null, null, 10.77, 106.69)
        )
        var openedRoute: Int? = null
        var openedStop: Int? = null
        var originPoint: PlacePoint? = null
        var destinationPoint: PlacePoint? = null
        var cleared = false

        compose.setContent {
            TravelGoTheme {
                HomeScreen(
                    state = HomeUiState(
                        initializing = false,
                        searchQuery = "ben thanh",
                        searchState = UnifiedSearchUiState.Success(
                            query = "ben thanh",
                            results = GroupedSearchResults("ben thanh", routes, stops, favorites)
                        )
                    ),
                    onOpenMapTab = {},
                    onOpenRouteSearch = {},
                    onOpenFavorites = {},
                    onTileError = {},
                    onClearSearch = { cleared = true },
                    onOpenRoute = { openedRoute = it },
                    onOpenStation = { openedStop = it },
                    onUseFavoriteAsOrigin = { originPoint = it },
                    onUseFavoriteAsDestination = { destinationPoint = it }
                )
            }
        }

        val routesTop = compose.onNodeWithTag("search-group-Tuyến").fetchSemanticsNode().boundsInRoot.top
        val stopsTop = compose.onNodeWithTag("search-group-Trạm").fetchSemanticsNode().boundsInRoot.top
        val favsTop = compose.onNodeWithTag("search-group-Yêu thích")
            .fetchSemanticsNode().boundsInRoot.top
        assertTrue("Expected Tuyến < Trạm < Yêu thích", routesTop < stopsTop && stopsTop < favsTop)

        compose.onNodeWithTag("search-route-1").performClick()
        assertEquals(1, openedRoute)

        compose.onNodeWithTag("search-stop-10").performClick()
        assertEquals(10, openedStop)

        compose.onNodeWithTag("home-search-results")
            .performScrollToNode(hasTestTag("search-favorite-99"))
        compose.onNodeWithTag("search-favorite-99").performClick()
        compose.onNodeWithText("Dùng làm điểm đi / điểm đến").assertIsDisplayed()
        compose.onNodeWithTag("favorite-use-origin").performClick()
        assertEquals("Cà phê Bến Thành", originPoint?.name)

        compose.onNodeWithTag("home-search-results")
            .performScrollToNode(hasTestTag("search-favorite-99"))
        compose.onNodeWithTag("search-favorite-99").performClick()
        compose.onNodeWithTag("favorite-use-destination").performClick()
        assertEquals("Cà phê Bến Thành", destinationPoint?.name)

        compose.onNodeWithTag("home-search-clear").performClick()
        assertTrue(cleared)
    }

    @Test fun hidesEmptyGroupHeadersWhenOnlyRoutesMatch() {
        val routes = listOf(
            SearchResult.RouteResult(81, "60-1", "BX Miền Tây - BX Biên Hòa", "")
        )
        compose.setContent {
            TravelGoTheme {
                HomeScreen(
                    state = HomeUiState(
                        initializing = false,
                        searchQuery = "60",
                        searchState = UnifiedSearchUiState.Success(
                            query = "60",
                            results = GroupedSearchResults("60", routes = routes)
                        )
                    ),
                    onOpenMapTab = {},
                    onOpenRouteSearch = {},
                    onOpenFavorites = {},
                    onTileError = {}
                )
            }
        }

        compose.onNodeWithTag("search-group-Tuyến").assertIsDisplayed()
        compose.onNodeWithTag("search-group-Trạm").assertDoesNotExist()
        compose.onNodeWithTag("search-group-Yêu thích").assertDoesNotExist()
        compose.onNodeWithTag("search-find-address").assertDoesNotExist()
    }

    @Test fun limitsDisplayedRoutesAndStopsToTopClosestAndHidesOsmButton() {
        val routes = (1..6).map { i ->
            SearchResult.RouteResult(i, "0$i", "Tuyến mẫu $i", "A → B")
        }
        val stops = (1..6).map { i ->
            SearchResult.StopResult(100 + i, "Trạm mẫu $i", "Địa chỉ $i")
        }
        compose.setContent {
            TravelGoTheme {
                HomeScreen(
                    state = HomeUiState(
                        initializing = false,
                        searchQuery = "mau",
                        searchState = UnifiedSearchUiState.Success(
                            query = "mau",
                            results = GroupedSearchResults("mau", routes = routes, stops = stops)
                        )
                    ),
                    onOpenMapTab = {},
                    onOpenRouteSearch = {},
                    onOpenFavorites = {},
                    onTileError = {}
                )
            }
        }

        compose.onNodeWithTag("search-route-1").assertExists()
        compose.onNodeWithTag("search-route-2").assertExists()
        compose.onNodeWithTag("search-route-3").assertExists()
        compose.onNodeWithTag("search-route-4").assertDoesNotExist()

        compose.onNodeWithTag("search-stop-101").assertExists()
        compose.onNodeWithTag("search-stop-102").assertExists()
        compose.onNodeWithTag("search-stop-103").assertExists()
        compose.onNodeWithTag("search-stop-104").assertDoesNotExist()

        compose.onNodeWithTag("search-find-address").assertDoesNotExist()
        compose.onNodeWithText("Tìm địa chỉ qua OpenStreetMap").assertDoesNotExist()
    }

    @Test fun homeMapPreviewHasGrayBorderOverlayAndOpenMapPillTuckedInTopRightCorner() {
        var openMapClicks = 0
        compose.setContent {
            TravelGoTheme(darkTheme = false) {
                HomeScreen(
                    state = HomeUiState(initializing = false),
                    onOpenMapTab = { openMapClicks++ },
                    onOpenRouteSearch = {},
                    onOpenFavorites = {},
                    onTileError = {}
                )
            }
        }

        compose.onNodeWithTag("home-overview-list")
            .performScrollToNode(hasTestTag("home-map-preview"))
        val mapBounds = compose.onNodeWithTag("home-map-preview")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot

        // Phải có lớp viền xám bao quanh phần bản đồ
        val borderNode = compose.onNodeWithTag("home-map-preview-border", useUnmergedTree = true)
            .assertExists()
            .fetchSemanticsNode()
        val hasBorder = borderNode.layoutInfo.getModifierInfo().any {
            it.modifier.javaClass.simpleName.contains("Border", ignoreCase = true)
        }
        assertTrue("Expected dedicated gray border overlay around map preview", hasBorder)

        // Nút "Mở bản đồ" nằm sát góc trên bên phải của khung bản đồ (không bị đẩy xuống bởi minTouchTarget)
        val openButtonBounds = compose.onNodeWithTag("home-map-open-button", useUnmergedTree = true)
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val maxCornerInsetPx = with(compose.density) { 12.dp.toPx() }
        val topGap = openButtonBounds.top - mapBounds.top
        val rightGap = mapBounds.right - openButtonBounds.right
        assertTrue(
            "Expected Mở bản đồ pill tucked near top corner (<= ${maxCornerInsetPx}px), got topGap=$topGap",
            topGap in 0f..maxCornerInsetPx
        )
        assertTrue(
            "Expected Mở bản đồ pill tucked near right corner (<= ${maxCornerInsetPx}px), got rightGap=$rightGap",
            rightGap in 0f..maxCornerInsetPx
        )

        compose.onNodeWithTag("home-map-open-button", useUnmergedTree = true).performClick()
        assertEquals(1, openMapClicks)
    }

    @Test fun quickActionTileOpensGuideInsteadOfRoutesShortcut() {
        var guideClicks = 0
        compose.setContent {
            TravelGoTheme {
                HomeScreen(
                    state = HomeUiState(initializing = false),
                    onOpenMapTab = {},
                    onOpenRouteSearch = {},
                    onOpenFavorites = {},
                    onTileError = {},
                    onOpenFareGuide = { guideClicks++ }
                )
            }
        }

        compose.onNodeWithTag("home-routes-shortcut").assertDoesNotExist()
        compose.onNodeWithText("Tuyến xe").assertDoesNotExist()
        compose.onNodeWithTag("home-guide-shortcut").assertIsDisplayed().performClick()
        assertEquals(1, guideClicks)
    }
}
