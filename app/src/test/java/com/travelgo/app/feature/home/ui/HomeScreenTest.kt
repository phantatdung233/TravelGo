package com.travelgo.app.feature.home.ui

import android.app.Application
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
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.theme.TravelGoTheme
import com.travelgo.app.core.domain.GroupedSearchResults
import com.travelgo.app.core.domain.SearchResult
import com.travelgo.app.core.model.FavoritePlace
import com.travelgo.app.core.model.HOME_LABEL
import com.travelgo.app.core.model.WORK_LABEL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(sdk = [34], fontScale = 1.0f, application = Application::class)
class HomeScreenTest : HomeScreenChecks()

@Config(sdk = [34], fontScale = 1.3f, application = Application::class)
class HomeScreenLargeFontTest : HomeScreenChecks()

@RunWith(RobolectricTestRunner::class)
abstract class HomeScreenChecks {
    @get:Rule val compose = createComposeRule()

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
        compose.onNodeWithText("Hôm nay bạn đi đâu?").assertIsDisplayed()
        compose.onNodeWithTag("home-overview-list")
            .performScrollToNode(hasTestTag("home-map-preview"))
        compose.onNodeWithTag("home-map-preview").assertHeightIsEqualTo(200.dp)
        compose.onNodeWithText("© OpenStreetMap contributors").assertExists()
        compose.onNodeWithTag("home-map-preview").performTouchInput { click(center) }
        assertEquals(1, openMapClicks)
        compose.onNodeWithTag("home-overview-list")
            .performScrollToNode(hasTestTag("home-nearby-shortcut"))
        compose.onNodeWithTag("home-nearby-shortcut").performClick()
        assertEquals(2, openMapClicks)
    }

    @Test fun swipeFromPreviewScrollsToNearestStopAndShortcuts() {
        compose.setContent {
            TravelGoTheme {
                Box(Modifier.height(350.dp)) {
                    HomeScreen(
                        state = HomeUiState(
                            initializing = false,
                            nearestStop = HomeNearestStop(
                                stationId = 35,
                                name = "Công trường Quách Thị Trang",
                                distanceMeters = 140.0,
                                routeNumbers = listOf("01", "19", "53", "152")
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
        compose.onNodeWithTag("home-map-preview").performTouchInput {
            swipe(Offset(center.x, center.y + 40f), Offset(center.x, center.y - 180f))
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("home-nearest-stop"))
        compose.onNodeWithText("Công trường Quách Thị Trang").assertIsDisplayed()
        compose.onNodeWithText("140 m").assertIsDisplayed()
    }

    @Test fun tileErrorKeepsAttributionAndShortcuts() {
        compose.setContent {
            TravelGoTheme {
                HomeScreen(HomeUiState(initializing = false, tileError = true), {}, {}, {}, {})
            }
        }
        compose.onNodeWithText("Không tải được bản đồ.").assertIsDisplayed()
        compose.onNodeWithText("© OpenStreetMap contributors").assertIsDisplayed()
        compose.onNodeWithTag("home-nearby-shortcut").assertIsDisplayed()
    }

    @Test fun commuteCardsShownOnlyWhenBothReservedLabelsExist() {
        val home = FavoritePlace(10L, "Nhà tôi", HOME_LABEL, null, 10.77, 106.69, 1)
        val work = FavoritePlace(20L, "Công ty", WORK_LABEL, null, 10.78, 106.70, 2)
        val navigated = mutableListOf<Pair<Long, Long>>()

        compose.setContent {
            TravelGoTheme {
                HomeScreen(
                    state = HomeUiState(initializing = false, commutePair = home to work),
                    onOpenMapTab = {},
                    onOpenRouteSearch = {},
                    onOpenFavorites = {},
                    onTileError = {},
                    onOpenCommute = { from, to -> navigated.add(from to to) }
                )
            }
        }

        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("commute-home-to-work"))
        compose.onNodeWithTag("commute-home-to-work").assertIsDisplayed().performClick()
        compose.onNodeWithTag("commute-work-to-home").assertIsDisplayed().performClick()
        compose.onNodeWithText("Sửa").assertIsDisplayed()
        assertEquals(listOf(10L to 20L, 20L to 10L), navigated)
    }

    @Test fun missingReservedLabelShowsGuideTextInsteadOfCommuteCards() {
        compose.setContent {
            TravelGoTheme {
                HomeScreen(HomeUiState(initializing = false, commutePair = null), {}, {}, {}, {})
            }
        }

        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Địa điểm yêu thích"))
        compose.onNodeWithText("Gán Nhà và Nơi làm để dùng lộ trình quen thuộc.")
            .assertIsDisplayed()
        compose.onNodeWithText("Địa điểm yêu thích").assertIsDisplayed()
        compose.onNodeWithTag("commute-home-to-work").assertDoesNotExist()
        compose.onNodeWithTag("commute-work-to-home").assertDoesNotExist()
    }

    @Test fun shortQueryShowsOnlyFindAddressActionWithoutLocalGroups() {
        var addressQuery: String? = null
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
                    onTileError = {},
                    onFindAddress = { addressQuery = it }
                )
            }
        }

        compose.onNodeWithTag("home-map-preview").assertDoesNotExist()
        compose.onNodeWithTag("search-group-Tuyến").assertDoesNotExist()
        compose.onNodeWithTag("search-group-Trạm").assertDoesNotExist()
        compose.onNodeWithTag("search-find-address").assertIsDisplayed().performClick()
        assertEquals("b", addressQuery)
    }

    @Test fun emptyStateShowsMessageAndKeepsFindAddressClickable() {
        var searchedAddress = ""
        compose.setContent {
            TravelGoTheme {
                HomeScreen(
                    state = HomeUiState(
                        initializing = false,
                        searchQuery = "xyz",
                        searchState = UnifiedSearchUiState.Empty("xyz")
                    ),
                    onOpenMapTab = {},
                    onOpenRouteSearch = {},
                    onOpenFavorites = {},
                    onTileError = {},
                    onFindAddress = { searchedAddress = it }
                )
            }
        }
        compose.onNodeWithText("Không tìm thấy kết quả cho \"xyz\".").assertIsDisplayed()
        compose.onNodeWithTag("search-find-address").assertIsDisplayed().performClick()
        assertEquals("xyz", searchedAddress)
    }

    @Test fun errorStateAllowsRetryAndKeepsFindAddressClickable() {
        var retried = false
        var searchedAddress = ""
        compose.setContent {
            TravelGoTheme {
                HomeScreen(
                    state = HomeUiState(
                        initializing = false,
                        searchQuery = "ben thanh",
                        searchState = UnifiedSearchUiState.Error("ben thanh"),
                        baselineError = true
                    ),
                    onOpenMapTab = {},
                    onOpenRouteSearch = {},
                    onOpenFavorites = {},
                    onTileError = {},
                    onRetrySearch = { retried = true },
                    onFindAddress = { searchedAddress = it }
                )
            }
        }
        compose.onNodeWithText("Không tải được dữ liệu tuyến và trạm.").assertIsDisplayed()
        compose.onNodeWithText("Thử lại").performClick()
        compose.onNodeWithTag("search-find-address").assertIsDisplayed().performClick()
        assertTrue(retried)
        assertEquals("ben thanh", searchedAddress)
    }

    @Test fun groupedResultsNavigateAndOpenFavoriteRoleSheet() {
        val routes = listOf(
            SearchResult.RouteResult(1, "01", "Bến Thành - Chợ Lớn", "Bến Thành → Chợ Lớn")
        )
        val stops = listOf(
            SearchResult.StopResult(10, "Chợ Bến Thành", "Quận 1")
        )
        val favorites = listOf(
            SearchResult.FavoriteResult(99L, "Cà phê Bến Thành", HOME_LABEL, null, 10.77, 106.69)
        )
        var openedRoute: Int? = null
        var openedStop: Int? = null
        var originId: Long? = null
        var destinationId: Long? = null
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
                    onUseFavoriteAsOrigin = { originId = it },
                    onUseFavoriteAsDestination = { destinationId = it }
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
        assertEquals(99L, originId)

        compose.onNodeWithTag("home-search-results")
            .performScrollToNode(hasTestTag("search-favorite-99"))
        compose.onNodeWithTag("search-favorite-99").performClick()
        compose.onNodeWithTag("favorite-use-destination").performClick()
        assertEquals(99L, destinationId)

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
        compose.onNodeWithTag("search-find-address").assertIsDisplayed()
    }
}
