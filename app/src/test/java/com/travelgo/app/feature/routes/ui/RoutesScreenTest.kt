package com.travelgo.app.feature.routes.ui

import android.app.Application
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import com.travelgo.app.acceptance.readTestBaselineResource
import com.travelgo.app.core.baseline.AssetDataRepository
import com.travelgo.app.core.designsystem.theme.TravelGoTheme
import com.travelgo.app.core.domain.FavoriteRoutesRepository
import com.travelgo.app.core.model.OperatingHours
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

internal class FakeFavoriteRoutesRepository(
    initial: Set<Int> = emptySet()
) : FavoriteRoutesRepository {
    private val saved = MutableStateFlow(initial)

    override fun observeSavedRouteIds(): Flow<Set<Int>> = saved

    override suspend fun toggle(routeId: Int): Boolean {
        val current = saved.value
        val next = if (routeId in current) current - routeId else current + routeId
        saved.value = next
        return routeId in next
    }

    override suspend fun isSaved(routeId: Int): Boolean = routeId in saved.value
}

@Config(sdk = [34], fontScale = 1.0f, application = Application::class)
class RoutesScreenTest : RoutesChecks()

@Config(sdk = [34], fontScale = 1.3f, application = Application::class)
class RoutesLargeFontTest : RoutesChecks()

@RunWith(RobolectricTestRunner::class)
abstract class RoutesChecks {
    @get:Rule val compose = createComposeRule()

    @Test fun filtersActualBaselineByCategorySearchClearsAndSelectsRoute() {
        val dataRepo = AssetDataRepository(::readTestBaselineResource)
        val favRepo = FakeFavoriteRoutesRepository()
        val viewModel = RoutesViewModel(
            repository = dataRepo,
            favoriteRoutesRepository = favRepo,
            computeDispatcher = Dispatchers.Unconfined
        )
        var selectedRoute: RouteRow? = null

        compose.setContent {
            val state by viewModel.state.collectAsState()
            TravelGoTheme {
                RoutesScreen(
                    state = state,
                    onQuery = viewModel::setQuery,
                    onRetry = viewModel::retry,
                    onFilter = viewModel::setFilter,
                    onClearFilters = viewModel::clearFilters,
                    onToggleSaved = viewModel::toggleSaved,
                    onRoute = { selectedRoute = it }
                )
            }
        }
        compose.waitUntil(30000) { compose.onAllNodesWithTag("routes-list").fetchSemanticsNodes().isNotEmpty() }
        val search = compose.onNodeWithTag("routes-search-input")

        compose.onNodeWithText("Tuyến 01").assertIsDisplayed()
        search.performTextReplacement("60")
        compose.onNodeWithText("Tuyến 60-1").assertIsDisplayed()
        compose.onNodeWithText("Tuyến 01").assertDoesNotExist()

        search.performTextReplacement("ben thanh")
        compose.onNodeWithText("Tuyến 01").assertIsDisplayed()

        search.performTextReplacement("zzzzzz")
        compose.onNodeWithText("Không có tuyến phù hợp").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Xoá bộ lọc").performScrollTo().performClick()

        // Bộ lọc dạng dropdown: lọc chính xác Trợ giá, Không trợ giá, VinBus và nút Xoá lọc
        compose.onNodeWithTag("routes-filter-dropdown").assertIsDisplayed().performClick()
        compose.onNodeWithTag("routes-filter-special").assertDoesNotExist()
        compose.onNodeWithTag("routes-filter-subsidized").performClick()
        compose.onNodeWithTag("routes-list").performScrollToNode(hasText("Tuyến 01"))
        compose.onNodeWithText("Tuyến 01").assertIsDisplayed()

        compose.onNodeWithTag("routes-filter-dropdown").performClick()
        compose.onNodeWithTag("routes-filter-non_subsidized").performClick()
        compose.onNodeWithTag("routes-list").performScrollToNode(hasText("Tuyến 109"))
        compose.onNodeWithText("Tuyến 109").assertIsDisplayed()
        compose.onNodeWithText("Tuyến 01").assertDoesNotExist()

        compose.onNodeWithTag("routes-filter-dropdown").performClick()
        compose.onNodeWithTag("routes-filter-vinbus").performClick()
        compose.onNodeWithTag("routes-list").performScrollToNode(hasText("Tuyến D4"))
        compose.onNodeWithText("Tuyến D4").assertIsDisplayed()
        compose.onNodeWithText("Tuyến D2").assertDoesNotExist()

        compose.onNodeWithTag("routes-filter-reset").performClick()
        search.performTextReplacement("D4")
        compose.onNodeWithText("Tuyến D4").performClick()
        assertNotNull(selectedRoute)
        assertEquals("D4", selectedRoute!!.number)
    }

    @Test fun bookmarkAndArrowShareSameHorizontalCenterOnRouteCard() {
        val sampleRow = RouteRow(
            id = 1,
            number = "01",
            name = "Bến Thành - Bến xe buýt Chợ Lớn",
            endpoints = "Bến Thành → Chợ Lớn",
            fareVnd = 5000,
            operatingHours = OperatingHours(300, 1230),
            saved = false
        )
        compose.setContent {
            TravelGoTheme {
                RoutesScreen(
                    state = RoutesUiState(
                        rows = listOf(sampleRow),
                        loading = false,
                        totalCount = 1
                    ),
                    onQuery = {},
                    onRetry = {},
                    onRoute = {}
                )
            }
        }
        val bookmarkBounds = compose.onNodeWithTag("route-bookmark-1").fetchSemanticsNode().boundsInRoot
        val chevronBounds = compose.onNodeWithTag("route-chevron-1", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val bookmarkCenterX = (bookmarkBounds.left + bookmarkBounds.right) / 2f
        val chevronCenterX = (chevronBounds.left + chevronBounds.right) / 2f
        assertEquals(
            "Bookmark center X ($bookmarkCenterX) must align vertically with chevron center X ($chevronCenterX)",
            bookmarkCenterX,
            chevronCenterX,
            2f
        )
    }
}
