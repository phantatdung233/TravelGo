package com.travelgo.app.feature.favorites.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.travelgo.app.core.designsystem.theme.TravelGoTheme
import com.travelgo.app.core.model.OperatingHours
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(sdk = [34], fontScale = 1.0f, qualifiers = "w360dp-h800dp", application = Application::class)
class FavoritesScreenTest : FavoritesScreenChecks()

@Config(sdk = [34], fontScale = 1.3f, qualifiers = "w360dp-h800dp", application = Application::class)
class FavoritesScreenLargeFontTest : FavoritesScreenChecks()

@RunWith(RobolectricTestRunner::class)
abstract class FavoritesScreenChecks {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun showsLoadingStateWithStopsAndRoutesTabsOnly() {
        compose.setContent {
            TravelGoTheme {
                FavoritesScreen(
                    state = FavoritesScreenState(loading = true),
                    onRetry = {}
                )
            }
        }
        compose.onNodeWithText("Yêu thích").assertIsDisplayed()
        compose.onNodeWithTag("favorites-tab-stops").assertIsDisplayed().assertIsSelected()
        compose.onNodeWithTag("favorites-tab-routes").assertIsDisplayed()
        compose.onNodeWithTag("favorites-loading").assertIsDisplayed()
        compose.onNodeWithText("Cố định").assertDoesNotExist()
        compose.onNodeWithText("Nhà").assertDoesNotExist()
        compose.onNodeWithText("Nơi làm").assertDoesNotExist()
        compose.onNodeWithText("Thêm địa điểm").assertDoesNotExist()
    }

    @Test
    fun showsEmptyStatesForStopsAndRoutesTabs() {
        compose.setContent {
            TravelGoTheme {
                FavoritesScreen(
                    state = FavoritesScreenState(loading = false),
                    onRetry = {}
                )
            }
        }
        compose.onNodeWithTag("favorites-stops-empty").assertIsDisplayed()
        compose.onNodeWithText("Chưa có trạm yêu thích").assertIsDisplayed()

        compose.onNodeWithTag("favorites-tab-routes").performClick()
        compose.onNodeWithTag("favorites-tab-routes").assertIsSelected()
        compose.onNodeWithTag("favorites-routes-empty").assertIsDisplayed()
        compose.onNodeWithText("Chưa có tuyến yêu thích").assertIsDisplayed()
    }

    @Test
    fun showsErrorStateAndRetryAction() {
        var retried = false
        compose.setContent {
            TravelGoTheme {
                FavoritesScreen(
                    state = FavoritesScreenState(loading = false, errorMessage = "Lỗi đọc dữ liệu"),
                    onRetry = { retried = true }
                )
            }
        }
        compose.onNodeWithText("Lỗi đọc dữ liệu").assertIsDisplayed()
        compose.onNodeWithText("Thử lại").performClick()
        assertTrue(retried)
    }

    @Test
    fun switchesBetweenSavedStopsAndSavedRoutesAndHandlesOpenAndToggle() {
        val state = FavoritesScreenState(
            loading = false,
            savedStops = listOf(
                SavedStopSummary(
                    stationId = 35,
                    name = "Bến xe buýt Sài Gòn",
                    address = "Quận 1",
                    routeNumbers = listOf("01", "19")
                )
            ),
            savedRoutes = listOf(
                SavedRouteSummary(
                    routeId = 19,
                    routeNo = "19",
                    name = "Bến Thành - ĐH Quốc Gia",
                    fareVnd = 7000,
                    operatingHours = OperatingHours(300, 1260)
                )
            )
        )
        var openedStation = -1
        var toggledStop = -1
        var openedRoute = -1
        var toggledRoute = -1

        compose.setContent {
            TravelGoTheme {
                FavoritesScreen(
                    state = state,
                    onRetry = {},
                    onOpenStation = { openedStation = it },
                    onToggleSavedStop = { toggledStop = it },
                    onOpenRoute = { openedRoute = it },
                    onToggleSavedRoute = { toggledRoute = it }
                )
            }
        }

        compose.onNodeWithTag("saved-stop-35").assertIsDisplayed().performClick()
        assertEquals(35, openedStation)
        compose.onNodeWithTag("saved-stop-toggle-35").performClick()
        assertEquals(35, toggledStop)
        compose.onNodeWithTag("saved-route-19").assertDoesNotExist()

        compose.onNodeWithTag("favorites-tab-routes").performClick()
        compose.onNodeWithTag("saved-route-19").assertIsDisplayed().performClick()
        assertEquals(19, openedRoute)
        compose.onNodeWithTag("saved-route-toggle-19").performClick()
        assertEquals(19, toggledRoute)
        compose.onNodeWithTag("saved-stop-35").assertDoesNotExist()
    }

    @Test
    fun filtersSavedStopsAndRoutesBySearchQueryAndClearsEmptySearch() {
        var state by mutableStateOf(
            FavoritesScreenState(
                loading = false,
                savedStops = listOf(
                    SavedStopSummary(
                        stationId = 35,
                        name = "Bến xe buýt Sài Gòn",
                        address = "Quận 1",
                        routeNumbers = listOf("01", "19")
                    ),
                    SavedStopSummary(
                        stationId = 99,
                        name = "Cầu Thủ Thiêm",
                        address = "TP Thủ Đức",
                        routeNumbers = listOf("150")
                    )
                ),
                savedRoutes = listOf(
                    SavedRouteSummary(
                        routeId = 19,
                        routeNo = "19",
                        name = "Bến Thành - ĐH Quốc Gia",
                        fareVnd = 7000,
                        operatingHours = OperatingHours(300, 1260)
                    ),
                    SavedRouteSummary(
                        routeId = 1,
                        routeNo = "01",
                        name = "Bến Thành - Chợ Lớn",
                        fareVnd = 5000,
                        operatingHours = OperatingHours(300, 1230)
                    )
                )
            )
        )

        compose.setContent {
            TravelGoTheme {
                FavoritesScreen(
                    state = state,
                    onRetry = {},
                    onQueryChange = { next ->
                        state = state.copy(
                            query = next,
                            filteredStops = filterSavedStops(state.savedStops, next),
                            filteredRoutes = filterSavedRoutes(state.savedRoutes, next)
                        )
                    }
                )
            }
        }

        compose.onNodeWithTag("favorites-search-input").assertIsDisplayed()
            .performTextReplacement("thu thiem")
        compose.onNodeWithTag("saved-stop-99").assertIsDisplayed()
        compose.onNodeWithTag("saved-stop-35").assertDoesNotExist()

        compose.onNodeWithTag("favorites-search-input").performTextReplacement("khong ton tai")
        compose.onNodeWithTag("favorites-stops-search-empty").assertIsDisplayed()
        compose.onNodeWithText("Xoá từ khoá").performClick()
        compose.onNodeWithTag("saved-stop-35").assertIsDisplayed()
        compose.onNodeWithTag("saved-stop-99").assertIsDisplayed()

        compose.onNodeWithTag("favorites-tab-routes").performClick()
        compose.onNodeWithTag("favorites-search-input").performTextReplacement("19")
        compose.onNodeWithTag("saved-route-19").assertIsDisplayed()
        compose.onNodeWithTag("saved-route-1").assertDoesNotExist()
    }
}
