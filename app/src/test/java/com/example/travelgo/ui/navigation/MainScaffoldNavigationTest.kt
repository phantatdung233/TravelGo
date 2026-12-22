package com.example.travelgo.ui.navigation

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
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
        val moreTab = composeRule.onNode(navTab("Thêm"))

        homeTab.assertExists().assertIsSelected()
        mapTab.assertExists().assertIsNotSelected()
        routesTab.assertExists().assertIsNotSelected()
        moreTab.assertExists().assertIsNotSelected()

        val leftPositions = listOf(homeTab, mapTab, routesTab, moreTab).map {
            it.fetchSemanticsNode().boundsInRoot.left
        }
        assertTrue(
            "Expected fixed tab order Trang chính < Bản đồ < Tuyến < Thêm, got left bounds $leftPositions",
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

        // Mở tab không phải startDestination (Tuyến) và cuộn tới mục cuối
        composeRule.onNode(navTab("Tuyến")).performClick()
        composeRule.onNode(navTab("Tuyến")).assertIsSelected()
        composeRule.waitUntil(30000) { composeRule.onAllNodesWithTag("routes-list").fetchSemanticsNodes().isNotEmpty() }
        composeRule
            .onNodeWithTag("routes-list")
            .performScrollToNode(hasText("20"))
        composeRule.onNodeWithText("20").assertIsDisplayed()

        // Chuyển qua Bản đồ -> Thêm -> Trang chính rồi quay lại Tuyến: vị trí cuộn được khôi phục
        composeRule.onNode(navTab("Bản đồ")).performClick()
        composeRule.onNode(navTab("Bản đồ")).assertIsSelected()

        composeRule.onNode(navTab("Thêm")).performClick()
        composeRule.onNode(navTab("Thêm")).assertIsSelected()

        composeRule.onNode(navTab("Trang chính")).performClick()
        composeRule.onNode(navTab("Trang chính")).assertIsSelected()

        composeRule.onNode(navTab("Tuyến")).performClick()
        composeRule.onNode(navTab("Tuyến")).assertIsSelected()
        composeRule.waitUntil(30000) { composeRule.onAllNodesWithTag("routes-list").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithText("20").assertIsDisplayed()

        // Chạm lại chính tab Tuyến đang chọn: không pop/tạo lại màn, vị trí cuộn giữ nguyên
        composeRule.onNode(navTab("Tuyến")).performClick()
        composeRule.onNodeWithText("20").assertIsDisplayed()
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
        composeRule.onNodeWithText("01").assertIsDisplayed()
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
            .performScrollToNode(hasText("20"))

        composeRule.onNode(navTab("Thêm")).performClick()
        composeRule.onNode(navTab("Thêm")).assertIsSelected()

        // Bấm Back từ một tab phụ quay trực tiếp về Trang chính (popUpTo startDestination)
        composeRule.runOnIdle {
            backDispatcher!!.onBackPressed()
        }
        composeRule.onNode(navTab("Trang chính")).assertIsSelected()

        // Mở lại Bản đồ: trạng thái cuộn trước đó vẫn còn
        composeRule.onNode(navTab("Tuyến")).performClick()
        composeRule.onNodeWithText("20").assertIsDisplayed()
    }

    @Test
    fun opensFavoritesScreenFromMoreTabAndKeepsMoreSelected() {
        composeRule.setContent {
            TravelGoTheme {
                MainScaffold()
            }
        }

        composeRule.onNode(navTab("Thêm")).performClick()
        composeRule.onNode(navTab("Thêm")).assertIsSelected()
        composeRule.onNodeWithText("Địa điểm yêu thích").assertIsDisplayed().performClick()
        composeRule.onNode(navTab("Thêm")).assertIsSelected()
        composeRule.onNodeWithText("Chưa có địa điểm yêu thích. Lưu một trạm hoặc địa chỉ để dùng lại.")
            .assertIsDisplayed()
    }
}
