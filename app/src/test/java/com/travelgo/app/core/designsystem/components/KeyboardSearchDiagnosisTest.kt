package com.travelgo.app.core.designsystem.components

import android.app.Application
import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.travelgo.app.acceptance.readTestBaselineResource
import com.travelgo.app.core.baseline.AssetDataRepository
import com.travelgo.app.core.designsystem.theme.TravelGoTheme
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.SearchIndex
import com.travelgo.app.core.domain.StationIndex
import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.GeocodePlace
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.OperatingHours
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.feature.favorites.ui.FavoritesScreen
import com.travelgo.app.feature.favorites.ui.FavoritesScreenState
import com.travelgo.app.feature.favorites.ui.SavedRouteSummary
import com.travelgo.app.feature.favorites.ui.SavedStopSummary
import com.travelgo.app.feature.home.ui.HomeScreen
import com.travelgo.app.feature.home.ui.HomeUiState
import com.travelgo.app.feature.home.ui.HomeViewModel
import com.travelgo.app.feature.home.ui.UnifiedSearchUiState
import com.travelgo.app.feature.map.ui.MapUiState
import com.travelgo.app.feature.map.ui.StationMap
import com.travelgo.app.feature.placesearch.ui.PlaceSearchContent
import com.travelgo.app.feature.placesearch.ui.PlaceSearchStatus
import com.travelgo.app.feature.placesearch.ui.PlaceSearchUiState
import com.travelgo.app.feature.routes.ui.RouteRow
import com.travelgo.app.feature.routes.ui.RoutesScreen
import com.travelgo.app.feature.routes.ui.RoutesUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private class SpyKeyboardController : SoftwareKeyboardController {
    var showCount = 0
    var hideCount = 0
    override fun show() {
        showCount++
    }
    override fun hide() {
        hideCount++
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], fontScale = 1.0f, application = Application::class)
class KeyboardSearchDiagnosisTest {

    @get:Rule
    val compose = createComposeRule()

    private val baseline: BaselineData by lazy {
        runBlocking { AssetDataRepository(::readTestBaselineResource).loadBaseline() }
    }

    @Test
    fun homeSearchKeepsFocusWhileTypingAndClearingThenDismissesOnImeAndResultSelection() {
        val spyKeyboard = SpyKeyboardController()
        val viewModel = HomeViewModel(
            dataRepository = object : DataRepository {
                override suspend fun loadBaseline(): BaselineData = baseline
            },
            debounceMillis = 0L,
            searchDispatcher = Dispatchers.Unconfined
        )
        shadowOf(Looper.getMainLooper()).idle()
        var openedRouteId = -1

        compose.setContent {
            CompositionLocalProvider(LocalSoftwareKeyboardController provides spyKeyboard) {
                TravelGoTheme {
                    val state by viewModel.state.collectAsState()
                    HomeScreen(
                        state = state,
                        onOpenMapTab = {},
                        onOpenRouteSearch = {},
                        onOpenFavorites = {},
                        onTileError = {},
                        onSearchQueryChange = viewModel::updateSearchQuery,
                        onClearSearch = viewModel::clearSearch,
                        onOpenRoute = { openedRouteId = it }
                    )
                }
            }
        }

        // 1. Tap search input -> gains focus
        compose.onNodeWithTag("home-search-input").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("home-search-input").assertIsFocused()

        // 2. Type 1st character -> MUST NOT lose focus (no mid-typing auto-hide!)
        compose.onNodeWithTag("home-search-input").performTextInput("b")
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
        compose.onNodeWithTag("home-search-input").assertIsFocused()
        assertEquals("Keyboard must not hide on 1st character", 0, spyKeyboard.hideCount)

        // 3. No "Nhập ít nhất 2 ký tự" text
        compose.onNodeWithText("Nhập ít nhất 2 ký tự", substring = true).assertDoesNotExist()

        // 4. Continue typing seamlessly without re-tapping
        compose.onNodeWithTag("home-search-input").performTextInput("en")
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
        compose.onNodeWithTag("home-search-input").assertIsFocused()
        assertEquals("ben", viewModel.state.value.searchQuery)
        assertEquals("Keyboard must remain open while typing", 0, spyKeyboard.hideCount)

        // 5. Tapping clear X clears query AND keeps focus so user can retype immediately
        compose.onNodeWithTag("home-search-clear").performClick()
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
        assertEquals("", viewModel.state.value.searchQuery)
        compose.onNodeWithTag("home-search-input").assertIsFocused()
        assertEquals("Clearing query should not unexpectedly hide keyboard", 0, spyKeyboard.hideCount)

        // 6. Type new query and press IME Search -> keyboard hides & focus clears
        compose.onNodeWithTag("home-search-input").performTextInput("01")
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
        compose.onNodeWithTag("home-search-input").performImeAction()
        compose.waitForIdle()
        compose.onNodeWithTag("home-search-input").assertIsNotFocused()
        assertTrue("IME Search must hide keyboard", spyKeyboard.hideCount >= 1)

        // 7. Re-focus, tap a route result -> keyboard hides & focus clears
        val hidesBeforeResult = spyKeyboard.hideCount
        compose.onNodeWithTag("home-search-input").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("home-search-input").assertIsFocused()
        val route01 = baseline.routes.single { it.routeNo == "01" }
        compose.onNodeWithTag("search-route-${route01.id}").performClick()
        compose.waitForIdle()
        assertEquals(route01.id, openedRouteId)
        compose.onNodeWithTag("home-search-input").assertIsNotFocused()
        assertTrue("Selecting route result must hide keyboard", spyKeyboard.hideCount > hidesBeforeResult)
    }

    @Test
    fun shortQueryNeverShowsTwoCharacterHintText() {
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
    }

    @Test
    fun routesSearchDismissesKeyboardOnImeSearchOnScrollAndOnSelectingRoute() {
        val spyKeyboard = SpyKeyboardController()
        val rows = baseline.routes.take(10).map { r ->
            RouteRow(
                id = r.id,
                number = r.routeNo,
                name = r.name,
                endpoints = "",
                fareVnd = r.fareVnd,
                operatingHours = r.operatingHours,
                saved = false
            )
        }
        var selectedRouteId = -1

        compose.setContent {
            CompositionLocalProvider(LocalSoftwareKeyboardController provides spyKeyboard) {
                TravelGoTheme {
                    RoutesScreen(
                        state = RoutesUiState(loading = false, rows = rows, totalCount = rows.size),
                        onQuery = {},
                        onRetry = {},
                        onRoute = { selectedRouteId = it.id }
                    )
                }
            }
        }

        // Case 1: Pressing IME Search/Done dismisses keyboard & clears focus
        compose.onNodeWithTag("routes-search-input").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("routes-search-input").assertIsFocused()
        compose.onNodeWithTag("routes-search-input").performImeAction()
        compose.waitForIdle()
        compose.onNodeWithTag("routes-search-input").assertIsNotFocused()
        assertTrue("Expected keyboard hide on IME action", spyKeyboard.hideCount >= 1)

        // Case 2: Scrolling results dismisses keyboard & clears focus
        val hidesBeforeScroll = spyKeyboard.hideCount
        compose.onNodeWithTag("routes-search-input").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("routes-search-input").assertIsFocused()
        compose.onNodeWithTag("routes-list").performTouchInput { swipeUp() }
        compose.waitForIdle()
        compose.onNodeWithTag("routes-search-input").assertIsNotFocused()
        assertTrue("Expected keyboard hide on scroll", spyKeyboard.hideCount > hidesBeforeScroll)

        // Case 3: Selecting a route dismisses keyboard & clears focus
        val hidesBeforeClick = spyKeyboard.hideCount
        compose.onNodeWithTag("routes-search-input").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("routes-search-input").assertIsFocused()
        compose.onNodeWithTag("routes-list")
            .performTouchInput { swipeUp() }
        compose.waitForIdle()
        // Re-focus and tap a currently visible route card
        val visibleRoute = rows.last()
        compose.onNodeWithTag("routes-search-input").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("routes-search-input").assertIsFocused()
        val hidesBeforeVisibleClick = spyKeyboard.hideCount
        compose.onNodeWithTag("route-card-${visibleRoute.id}").performClick()
        compose.waitForIdle()
        assertEquals(visibleRoute.id, selectedRouteId)
        compose.onNodeWithTag("routes-search-input").assertIsNotFocused()
        assertTrue("Expected keyboard hide on selecting route", spyKeyboard.hideCount > hidesBeforeVisibleClick)
        assertTrue(hidesBeforeClick >= 1)
    }

    @Test
    fun mapSearchDismissesKeyboardOnSelectingStopAndOnImeSearch() {
        val spyKeyboard = SpyKeyboardController()
        val index = StationIndex(baseline)
        val searchIdx = SearchIndex.from(data = baseline)
        var selectedStopId: Int? = null

        compose.setContent {
            CompositionLocalProvider(LocalSoftwareKeyboardController provides spyKeyboard) {
                TravelGoTheme {
                    Box(Modifier.fillMaxSize()) {
                        StationMap(
                            state = MapUiState(
                                index = index,
                                radius = 500,
                                searchIndex = searchIdx
                            ),
                            onOpenSettings = {},
                            onRetryTiles = {},
                            onTileError = {},
                            onStation = {},
                            onRetry = {},
                            onSelectStop = { selectedStopId = it }
                        )
                    }
                }
            }
        }

        // Case 1: IME Search dismisses keyboard on map search
        compose.onNodeWithTag("map-search-input").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("map-search-input").assertIsFocused()
        compose.onNodeWithTag("map-search-input").performTextReplacement("chợ")
        compose.waitForIdle()
        compose.onNodeWithTag("map-search-input").performImeAction()
        compose.waitForIdle()
        compose.onNodeWithTag("map-search-input").assertIsNotFocused()
        assertTrue("Expected keyboard hide on IME action on map", spyKeyboard.hideCount >= 1)

        // Case 2: Re-focus and select a stop result -> keyboard MUST hide & focus MUST clear
        val hidesBeforePick = spyKeyboard.hideCount
        compose.onNodeWithTag("map-search-input").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("map-search-input").assertIsFocused()
        val firstStop = index.search("chợ")!!.first()
        compose.onNodeWithTag("map-search-stop-${firstStop.id}").performClick()
        compose.waitForIdle()

        assertEquals(firstStop.id, selectedStopId)
        compose.onNodeWithTag("map-search-input").assertIsNotFocused()
        assertTrue("Expected keyboard hide after selecting stop on map", spyKeyboard.hideCount > hidesBeforePick)
    }

    @Test
    fun favoritesSearchDismissesKeyboardOnImeTabSwitchAndItemSelection() {
        val spyKeyboard = SpyKeyboardController()
        val state = FavoritesScreenState(
            loading = false,
            savedStops = listOf(SavedStopSummary(35, "Bến Thành", "Quận 1", listOf("01"))),
            savedRoutes = listOf(SavedRouteSummary(1, "01", "Bến Thành - Chợ Lớn", 5000, OperatingHours(300, 1230)))
        )
        var openedRoute = -1

        compose.setContent {
            CompositionLocalProvider(LocalSoftwareKeyboardController provides spyKeyboard) {
                TravelGoTheme {
                    FavoritesScreen(
                        state = state,
                        onRetry = {},
                        onOpenStation = {},
                        onToggleSavedStop = {},
                        onOpenRoute = { openedRoute = it },
                        onToggleSavedRoute = {}
                    )
                }
            }
        }

        // IME Search dismisses
        compose.onNodeWithTag("favorites-search-input").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("favorites-search-input").assertIsFocused()
        compose.onNodeWithTag("favorites-search-input").performImeAction()
        compose.waitForIdle()
        compose.onNodeWithTag("favorites-search-input").assertIsNotFocused()
        assertTrue(spyKeyboard.hideCount >= 1)

        // Switching sub-tab dismisses
        val hidesBeforeTab = spyKeyboard.hideCount
        compose.onNodeWithTag("favorites-search-input").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("favorites-search-input").assertIsFocused()
        compose.onNodeWithTag("favorites-tab-routes").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("favorites-search-input").assertIsNotFocused()
        assertTrue(spyKeyboard.hideCount > hidesBeforeTab)

        // Selecting route dismisses
        val hidesBeforeItem = spyKeyboard.hideCount
        compose.onNodeWithTag("favorites-search-input").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("favorites-search-input").assertIsFocused()
        compose.onNodeWithTag("saved-route-1").performClick()
        compose.waitForIdle()
        assertEquals(1, openedRoute)
        compose.onNodeWithTag("favorites-search-input").assertIsNotFocused()
        assertTrue(spyKeyboard.hideCount > hidesBeforeItem)
    }

    @Test
    fun placeSearchDismissesKeyboardOnSelectingAutoSearchedResult() {
        val spyKeyboard = SpyKeyboardController()
        val place = GeocodePlace(
            shortName = "Chợ Bến Thành",
            fullAddress = "Chợ Bến Thành, Quận 1, TP.HCM",
            secondaryAddress = "Quận 1, TP.HCM",
            location = LatLng(10.7725, 106.6980),
            type = "market",
            outOfServiceArea = false
        )
        var picked: PlacePoint? = null

        compose.setContent {
            CompositionLocalProvider(LocalSoftwareKeyboardController provides spyKeyboard) {
                TravelGoTheme {
                    PlaceSearchContent(
                        state = PlaceSearchUiState(
                            query = "Chợ Bến",
                            status = PlaceSearchStatus.Success(listOf(place))
                        ),
                        onQueryChange = {},
                        onSearch = {},
                        onSelect = { picked = it }
                    )
                }
            }
        }

        compose.onNodeWithTag("place-search-input").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("place-search-input").assertIsFocused()
        compose.onNodeWithTag("place-search-result-0").performClick()
        compose.waitForIdle()
        assertEquals("Chợ Bến Thành", picked?.name)
        compose.onNodeWithTag("place-search-input").assertIsNotFocused()
        assertTrue("Selecting auto-searched address must hide keyboard", spyKeyboard.hideCount >= 1)
    }

    @Test
    fun tappingOutsideSearchBarDismissesKeyboardWithoutBlockingTyping() {
        val spyKeyboard = SpyKeyboardController()
        compose.setContent {
            CompositionLocalProvider(LocalSoftwareKeyboardController provides spyKeyboard) {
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
        }

        // Focus search bar
        compose.onNodeWithTag("home-search-input").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("home-search-input").assertIsFocused()

        // Tap empty area below the search bar -> must clear focus & hide keyboard
        compose.onNodeWithTag("home-search-results").performTouchInput {
            click(bottomCenter)
        }
        compose.waitForIdle()
        compose.onNodeWithTag("home-search-input").assertIsNotFocused()
        assertTrue("Tapping outside search bar must hide keyboard", spyKeyboard.hideCount >= 1)
    }
}
