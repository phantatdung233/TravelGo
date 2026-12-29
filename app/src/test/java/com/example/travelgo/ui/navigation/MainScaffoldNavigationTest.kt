package com.example.travelgo.ui.navigation

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.travelgo.ui.theme.TravelGoTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(sdk = [34], fontScale = 1.0f)
class MainScaffoldNavigationTest : MainScaffoldNavigationChecks()

@Config(sdk = [34], fontScale = 1.3f)
class MainScaffoldLargeFontNavigationTest : MainScaffoldNavigationChecks()

@RunWith(RobolectricTestRunner::class)
abstract class MainScaffoldNavigationChecks {

    @get:Rule
    val composeRule = createComposeRule()

    private fun navTab(label: String): SemanticsMatcher =
        hasText(label) and hasClickAction() and
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    @Test
    fun opensOnHomeTabWithFourFixedVietnameseTabsInOrder() {
        composeRule.setContent {
            TravelGoTheme {
                MainScaffold()
            }
        }

        val homeTab = composeRule.onNode(navTab("Trang chính"))
        val mapTab = composeRule.onNode(navTab("Bản đồ"))
        val routesTab = composeRule.onNode(navTab("Tuyến"))
        val settingsTab = composeRule.onNode(navTab("Cài đặt"))

        homeTab.assertExists().assertIsSelected()
        mapTab.assertExists().assertIsNotSelected()
        routesTab.assertExists().assertIsNotSelected()
        settingsTab.assertExists().assertIsNotSelected()

        val leftPositions = listOf(homeTab, mapTab, routesTab, settingsTab).map {
            it.fetchSemanticsNode().boundsInRoot.left
        }
        assertTrue(
            "Expected fixed tab order Trang chính < Bản đồ < Tuyến < Cài đặt, got left bounds $leftPositions",
            leftPositions.zipWithNext().all { (a, b) -> a < b }
        )
    }

    @Test
    fun switchingAndReselectingNonStartTabsPreservesScrollState() {
        composeRule.setContent {
            TravelGoTheme {
                MainScaffold()
            }
        }

        composeRule.onNode(navTab("Tuyến")).performClick()
        composeRule.onNode(navTab("Tuyến")).assertIsSelected()
        composeRule.waitUntil(30000) { composeRule.onAllNodesWithTag("routes-list").fetchSemanticsNodes().isNotEmpty() }
        composeRule
            .onNodeWithTag("routes-list")
            .performScrollToNode(hasText("Tuyến 20"))
        composeRule.onNodeWithText("Tuyến 20").assertIsDisplayed()

        composeRule.onNode(navTab("Bản đồ")).performClick()
        composeRule.onNode(navTab("Bản đồ")).assertIsSelected()

        composeRule.onNode(navTab("Cài đặt")).performClick()
        composeRule.onNode(navTab("Cài đặt")).assertIsSelected()

        composeRule.onNode(navTab("Trang chính")).performClick()
        composeRule.onNode(navTab("Trang chính")).assertIsSelected()

        composeRule.onNode(navTab("Tuyến")).performClick()
        composeRule.onNode(navTab("Tuyến")).assertIsSelected()
        composeRule.waitUntil(30000) { composeRule.onAllNodesWithTag("routes-list").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithText("Tuyến 20").assertIsDisplayed()

        composeRule.onNode(navTab("Tuyến")).performClick()
        composeRule.onNodeWithText("Tuyến 20").assertIsDisplayed()
    }

    @Test
    fun restoresSelectedTabAcrossConfigurationChange() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent {
            TravelGoTheme {
                MainScaffold()
            }
        }

        composeRule.onNode(navTab("Tuyến")).performClick()
        composeRule.onNode(navTab("Tuyến")).assertIsSelected()
        composeRule.waitUntil(30000) { composeRule.onAllNodesWithTag("routes-list").fetchSemanticsNodes().isNotEmpty() }

        restorationTester.emulateSavedInstanceStateRestore()

        composeRule.onNode(navTab("Tuyến")).assertIsSelected()
        composeRule.waitUntil(30000) { composeRule.onAllNodesWithTag("routes-list").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithText("Tuyến 01").assertIsDisplayed()
    }

    @Test
    fun pressingBackFromNonStartTabReturnsToHomeAndPreservesTabState() {
        var backDispatcher: androidx.activity.OnBackPressedDispatcher? = null
        composeRule.setContent {
            backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            TravelGoTheme {
                MainScaffold()
            }
        }

        composeRule.onNode(navTab("Tuyến")).performClick()
        composeRule.onNode(navTab("Tuyến")).assertIsSelected()
        composeRule.waitUntil(30000) { composeRule.onAllNodesWithTag("routes-list").fetchSemanticsNodes().isNotEmpty() }
        composeRule
            .onNodeWithTag("routes-list")
            .performScrollToNode(hasText("Tuyến 20"))

        composeRule.onNode(navTab("Cài đặt")).performClick()
        composeRule.onNode(navTab("Cài đặt")).assertIsSelected()

        composeRule.runOnIdle {
            backDispatcher!!.onBackPressed()
        }
        composeRule.onNode(navTab("Trang chính")).assertIsSelected()

        composeRule.onNode(navTab("Tuyến")).performClick()
        composeRule.onNodeWithText("Tuyến 20").assertIsDisplayed()
    }

    @Test
    fun keepsBottomBarVisibleAcrossSubScreensAndAllowsTabSwitch() {
        composeRule.setContent {
            TravelGoTheme {
                MainScaffold()
            }
        }

        // Mở Chi tiết tuyến từ tab Tuyến: giữ NavigationBar với tab Tuyến đang chọn
        composeRule.onNode(navTab("Tuyến")).performClick()
        composeRule.waitUntil(30000) { composeRule.onAllNodesWithTag("routes-list").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithText("Tuyến 01").performClick()
        composeRule.waitUntil(30000) { composeRule.onAllNodesWithTag("route-detail").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNode(navTab("Tuyến")).assertIsDisplayed().assertIsSelected()
        composeRule.onNodeWithContentDescription("Quay lại").performClick()

        // Mở Địa điểm yêu thích từ tab Cài đặt: vẫn giữ NavigationBar ở màn con
        composeRule.onNode(navTab("Cài đặt")).performClick()
        composeRule.onNode(navTab("Cài đặt")).assertIsSelected()
        composeRule.onNodeWithTag("settings-favorites").performClick()
        composeRule.waitUntil(10000) {
            composeRule.onAllNodesWithText("Cố định").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNode(navTab("Cài đặt")).assertIsDisplayed().assertIsSelected()
        composeRule.onNodeWithTag("favorites-list").performScrollToNode(hasText("Chưa có địa điểm"))
        composeRule.onNodeWithText("Chưa có địa điểm").assertIsDisplayed()

        // Chạm tab Trang chính trực tiếp từ màn con quay về Trang chính
        composeRule.onNode(navTab("Trang chính")).performClick()
        composeRule.onNode(navTab("Trang chính")).assertIsDisplayed().assertIsSelected()
        composeRule.onNodeWithText("Hôm nay bạn đi đâu?").assertIsDisplayed()
    }
}
