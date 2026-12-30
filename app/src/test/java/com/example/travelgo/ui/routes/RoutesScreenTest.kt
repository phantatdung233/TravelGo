package com.example.travelgo.ui.routes

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.travelgo.ui.navigation.MainScaffold
import com.example.travelgo.ui.theme.TravelGoTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(sdk = [34], fontScale = 1.0f)
class RoutesScreenTest : RoutesChecks()

@Config(sdk = [34], fontScale = 1.3f)
class RoutesLargeFontTest : RoutesChecks()

@RunWith(RobolectricTestRunner::class)
abstract class RoutesChecks {
    @get:Rule val compose = createComposeRule()

    @Test fun filtersActualBaselineByCategorySearchClearsAndOpensDetail() {
        compose.setContent { TravelGoTheme { MainScaffold() } }
        compose.onNode(
            hasText("Tuyến") and hasClickAction() and
                SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        ).performClick()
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
        compose.waitUntil(30000) { compose.onAllNodesWithTag("route-detail").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Tuyến D4").assertIsDisplayed()
    }

    @Test fun bookmarkAndArrowShareSameHorizontalCenterOnRouteCard() {
        val sampleRow = RouteRow(
            id = 1,
            number = "01",
            name = "Bến Thành - Bến xe buýt Chợ Lớn",
            endpoints = "Bến Thành → Chợ Lớn",
            fareVnd = 5000,
            operatingHours = com.example.travelgo.domain.model.OperatingHours(300, 1230),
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
        org.junit.Assert.assertEquals(
            "Bookmark center X ($bookmarkCenterX) must align vertically with chevron center X ($chevronCenterX)",
            bookmarkCenterX,
            chevronCenterX,
            2f
        )
    }
}
