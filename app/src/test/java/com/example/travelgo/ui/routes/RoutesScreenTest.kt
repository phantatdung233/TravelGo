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

    @Test fun filtersActualBaselineClearsAndOpensDetail() {
        compose.setContent { TravelGoTheme { MainScaffold() } }
        compose.onNode(
            hasText("Tuyến") and hasClickAction() and
                SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        ).performClick()
        compose.waitUntil(30000) { compose.onAllNodesWithTag("routes-list").fetchSemanticsNodes().isNotEmpty() }
        val search = compose.onNode(hasSetTextAction())
        compose.onNodeWithText("01").assertIsDisplayed()
        search.performTextReplacement("60")
        compose.onNodeWithText("60-1").assertIsDisplayed()
        compose.onNodeWithText("01").assertDoesNotExist()
        search.performTextReplacement("ben thanh")
        compose.onNodeWithText("01").assertIsDisplayed()
        search.performTextReplacement("zzzzzz")
        compose.onNodeWithText("Không tìm thấy tuyến — thử số khác").assertIsDisplayed()
        compose.onNodeWithText("Xóa từ khóa").performClick()
        search.performTextReplacement("x")
        compose.onNodeWithText("01").assertIsDisplayed()
        search.performTextReplacement("62-4")
        compose.onNode(hasText("62-4") and hasAnyAncestor(hasTestTag("routes-list"))).assertIsDisplayed()
        search.performTextReplacement("DL01")
        compose.onNodeWithText("Tuyến đặc biệt — không tham gia tìm đường").assertIsDisplayed()
        search.performTextReplacement("water   bus")
        compose.onNodeWithText("Water Bus 01").assertIsDisplayed()
        search.performTextReplacement("D2")
        compose.onNode(hasText("D2") and hasAnyAncestor(hasTestTag("routes-list"))).performClick()
        compose.waitUntil(30000) { compose.onAllNodesWithText("Tuyến D2").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Tuyến D2").assertIsDisplayed()
    }
}
