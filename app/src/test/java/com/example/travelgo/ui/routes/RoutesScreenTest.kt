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

        // Lọc theo danh mục Đặc biệt & VinBus trên dữ liệu thật
        compose.onNodeWithTag("routes-filter-special").performScrollTo().performClick()
        compose.onNodeWithTag("routes-list").performScrollToNode(hasText("Tuyến DL01"))
        compose.onNodeWithText("Tuyến DL01").assertIsDisplayed()

        compose.onNodeWithTag("routes-filter-vinbus").performScrollTo().performClick()
        compose.onNodeWithTag("routes-list").performScrollToNode(hasText("Tuyến D4"))
        compose.onNodeWithText("Tuyến D4").assertIsDisplayed()

        compose.onNodeWithTag("routes-filter-all").performScrollTo().performClick()
        search.performTextReplacement("water   bus")
        compose.onNodeWithText("Tuyến Water Bus 01").assertIsDisplayed()

        search.performTextReplacement("D2")
        compose.onNodeWithText("Tuyến D2").performClick()
        compose.waitUntil(30000) { compose.onAllNodesWithTag("route-detail").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Tuyến D2").assertIsDisplayed()
    }
}
