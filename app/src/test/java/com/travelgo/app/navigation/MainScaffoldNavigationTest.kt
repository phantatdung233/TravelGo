package com.travelgo.app.navigation

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onChildAt
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.travelgo.app.HiltTestActivity
import com.travelgo.app.core.designsystem.theme.TravelGoTheme
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@HiltAndroidTest
@Config(sdk = [34], application = HiltTestApplication::class, fontScale = 1.0f)
class MainScaffoldNavigationTest : MainScaffoldNavigationChecks()

@HiltAndroidTest
@Config(sdk = [34], application = HiltTestApplication::class, fontScale = 1.3f)
class MainScaffoldLargeFontNavigationTest : MainScaffoldNavigationChecks()

@RunWith(RobolectricTestRunner::class)
abstract class MainScaffoldNavigationChecks {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<HiltTestActivity>()

    @Before
    fun injectHilt() {
        hiltRule.inject()
    }

    private fun navTab(label: String): SemanticsMatcher =
        (hasText(label) or hasContentDescription(label)) and hasClickAction() and
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    @Test
    fun opensOnHomeTabWithFiveFixedVietnameseTabsInOrder() {
        composeRule.setContent {
            TravelGoTheme {
                MainScaffold()
            }
        }

        val homeTab = composeRule.onNode(navTab("Trang chủ"))
        val favoritesTab = composeRule.onNode(navTab("Yêu thích"))
        val mapTab = composeRule.onNode(navTab("Bản đồ"))
        val routesTab = composeRule.onNode(navTab("Tuyến"))
        val settingsTab = composeRule.onNode(navTab("Cài đặt"))

        homeTab.assertExists().assertIsSelected()
        favoritesTab.assertExists().assertIsNotSelected()
        mapTab.assertExists().assertIsNotSelected()
        routesTab.assertExists().assertIsNotSelected()
        settingsTab.assertExists().assertIsNotSelected()

        val leftPositions = listOf(homeTab, favoritesTab, mapTab, routesTab, settingsTab).map {
            it.fetchSemanticsNode().boundsInRoot.left
        }
        assertTrue(
            "Expected fixed tab order Trang chủ < Yêu thích < Bản đồ < Tuyến < Cài đặt, got left bounds $leftPositions",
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

        composeRule.onNode(navTab("Trang chủ")).performClick()
        composeRule.onNode(navTab("Trang chủ")).assertIsSelected()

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
        composeRule.onNode(navTab("Trang chủ")).assertIsSelected()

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

        // Mở tab Yêu thích trực tiếp từ thanh điều hướng dưới đáy: có 2 tab Trạm và Tuyến
        composeRule.onNode(navTab("Yêu thích")).performClick()
        composeRule.onNode(navTab("Yêu thích")).assertIsDisplayed().assertIsSelected()
        composeRule.waitUntil(10000) {
            composeRule.onAllNodesWithTag("favorites-tab-stops").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("favorites-tab-stops").assertIsDisplayed()
        composeRule.onNodeWithTag("favorites-tab-routes").assertIsDisplayed()

        // Chạm tab Trang chủ trực tiếp quay về Trang chủ
        composeRule.onNode(navTab("Trang chủ")).performClick()
        composeRule.onNode(navTab("Trang chủ")).assertIsDisplayed().assertIsSelected()
        composeRule.onNodeWithText("Hôm nay bạn đi đâu?").assertIsDisplayed()
    }

    @Test
    fun opensVersionFromSettingsAndReturns() {
        composeRule.setContent {
            TravelGoTheme {
                MainScaffold()
            }
        }

        composeRule.onNode(navTab("Cài đặt")).performClick()
        composeRule.onNodeWithTag("settings-data-version").performClick()
        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodesWithText("Chưa đồng bộ dữ liệu").fetchSemanticsNodes().isNotEmpty()
        }
        for (label in listOf("Chưa đồng bộ dữ liệu", "118", "4.279")) {
            composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(label))
            composeRule.onNodeWithText(label).assertIsDisplayed()
        }
        composeRule.onNodeWithContentDescription("Quay lại").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("settings-list").performScrollToNode(hasText("Giới thiệu TravelGo"))
        composeRule.onNodeWithText("Giới thiệu TravelGo").assertIsDisplayed()
    }

    @Test
    fun mainScaffoldHomeCtaOpensRouteSearchScreen() {
        composeRule.setContent {
            TravelGoTheme {
                MainScaffold()
            }
        }

        composeRule.onNodeWithTag("home-route-search-cta").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Tìm đường").assertIsDisplayed()
        composeRule.onNodeWithTag("route-search-origin-field").assertIsDisplayed()
        composeRule.onNodeWithTag("route-search-destination-field").assertIsDisplayed()
    }

    @Test
    fun routeSearchOpensRealPlaceSearchSheetViaNavHostCallback() {
        composeRule.setContent {
            TravelGoTheme {
                MainScaffold()
            }
        }

        composeRule.onNodeWithTag("home-route-search-cta").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("route-search-destination-field").assertIsDisplayed().performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithText("Tìm địa chỉ").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Chọn trên bản đồ").assertDoesNotExist()
        composeRule.onNodeWithText("Trạm đã lưu").assertIsDisplayed()
        composeRule.onNodeWithText("Tìm địa chỉ").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithTag("place-search-input").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Tìm địa chỉ").assertIsDisplayed()
        composeRule.onNodeWithTag("place-search-input").assertIsDisplayed()
        composeRule.onNodeWithTag("place-search-submit").assertIsDisplayed()
    }

    @Test
    fun rapidDoubleBackFromSubScreenNeverEmptiesNavHostOrBlanksTabs() {
        composeRule.setContent {
            TravelGoTheme {
                MainScaffold()
            }
        }

        // Mở màn con Lịch sử tìm đường từ tab Cài đặt
        composeRule.onNode(navTab("Cài đặt")).performClick()
        composeRule.onNodeWithText("Lịch sử tìm đường").assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription("Quay lại").assertIsDisplayed()

        // Giả lập bấm đúp nút Quay lại liên tiếp trên cùng frame / trước khi màn con rời cây
        val backNode = composeRule.onNodeWithContentDescription("Quay lại").fetchSemanticsNode()
        val onClickAction = backNode.config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!
        composeRule.runOnIdle {
            onClickAction()
            onClickAction()
        }
        composeRule.waitForIdle()

        // Màn hình Cài đặt vẫn hiển thị đầy đủ (không bị trắng nền / mất NavHost)
        composeRule.onNodeWithText("Giới thiệu TravelGo").assertExists()

        // Chuyển sang các tab khác đều phải hiển thị đầy đủ nội dung, không chỉ hiện background
        composeRule.onNode(navTab("Trang chủ")).performClick()
        composeRule.onNodeWithText("Hôm nay bạn đi đâu?").assertIsDisplayed()

        composeRule.onNode(navTab("Tuyến")).performClick()
        composeRule.waitUntil(30_000) {
            composeRule.onAllNodesWithTag("routes-list").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("routes-list").assertIsDisplayed()
    }

    @Test
    fun selectingBottomTabRecoversEvenIfNavBackStackWasEmptied() {
        lateinit var controller: androidx.navigation.NavHostController
        composeRule.setContent {
            controller = androidx.navigation.compose.rememberNavController()
            TravelGoTheme {
                MainScaffold(navController = controller)
            }
        }

        composeRule.onNodeWithText("Hôm nay bạn đi đâu?").assertIsDisplayed()

        // Giả lập back stack bị làm rỗng hoàn toàn
        composeRule.runOnIdle {
            controller.popBackStack()
        }
        composeRule.waitForIdle()

        // Bấm tab khác phải tự khôi phục NavRoutes.MAIN_TABS và hiển thị đầy đủ nội dung
        composeRule.onNode(navTab("Cài đặt")).performClick()
        composeRule.onNodeWithText("Giới thiệu TravelGo").assertExists()

        composeRule.onNode(navTab("Trang chủ")).performClick()
        composeRule.onNodeWithText("Hôm nay bạn đi đâu?").assertIsDisplayed()
    }

    @Test
    fun switchingTabFromDeepScreenReusesMountedMainTabMapViewsWithoutRecreating() {
        fun collectMapViews(view: android.view.View, out: MutableList<org.osmdroid.views.MapView>) {
            if (view is org.osmdroid.views.MapView) out += view
            if (view is android.view.ViewGroup) {
                for (i in 0 until view.childCount) {
                    collectMapViews(view.getChildAt(i), out)
                }
            }
        }

        composeRule.setContent {
            TravelGoTheme {
                MainScaffold()
            }
        }

        // Chờ Home + Bản đồ + Tuyến đều đã mount
        composeRule.onNodeWithText("Hôm nay bạn đi đâu?").assertIsDisplayed()
        composeRule.onNode(navTab("Bản đồ")).performClick()
        composeRule.waitForIdle()
        composeRule.onNode(navTab("Tuyến")).performClick()
        composeRule.waitUntil(30_000) {
            composeRule.onAllNodesWithTag("routes-list").fetchSemanticsNodes().isNotEmpty()
        }

        val mapsBeforeDeepScreen = mutableListOf<org.osmdroid.views.MapView>()
        composeRule.runOnIdle {
            collectMapViews(composeRule.activity.window.decorView, mapsBeforeDeepScreen)
        }
        assertTrue(
            "Expected Home & Map MapViews to be mounted before entering deep screen, got ${mapsBeforeDeepScreen.size}",
            mapsBeforeDeepScreen.size >= 2
        )

        // Mở màn hình sâu: Chi tiết tuyến 01
        composeRule.onNodeWithText("Tuyến 01").performClick()
        composeRule.waitUntil(30_000) {
            composeRule.onAllNodesWithTag("route-detail").fetchSemanticsNodes().isNotEmpty()
        }

        // Chuyển thẳng từ Chi tiết tuyến sang Trang chủ: phải tái sử dụng nguyên các MapView đã mount,
        // không bị huỷ rồi dựng lại toàn bộ 5 tab trong 1 khung hình gây khựng.
        composeRule.onNode(navTab("Trang chủ")).performClick()
        composeRule.onNodeWithText("Hôm nay bạn đi đâu?").assertIsDisplayed()

        val mapsAfterReturnFromRoute = mutableListOf<org.osmdroid.views.MapView>()
        composeRule.runOnIdle {
            collectMapViews(composeRule.activity.window.decorView, mapsAfterReturnFromRoute)
        }
        assertTrue(
            "Expected previously mounted main-tab MapViews to be reused without recreation when returning from route detail",
            mapsBeforeDeepScreen.all { prev -> mapsAfterReturnFromRoute.any { current -> current === prev } }
        )

        // Tiếp tục đi sâu 2 tầng: Tuyến -> Chi tiết tuyến -> Chi tiết trạm -> chuyển thẳng sang Bản đồ
        composeRule.onNode(navTab("Tuyến")).performClick()
        composeRule.onNodeWithText("Tuyến 01").performClick()
        composeRule.waitUntil(30_000) {
            composeRule.onAllNodesWithTag("route-detail").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("route-detail")
            .performScrollToNode(hasTestTag("route-detail-stops-list"))
        composeRule.onNodeWithTag("route-detail-stops-list")
            .onChildAt(0)
            .performClick()
        composeRule.waitUntil(30_000) {
            composeRule.onAllNodesWithText("Chi tiết trạm").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNode(navTab("Bản đồ")).performClick()
        composeRule.onNode(navTab("Bản đồ")).assertIsSelected()

        val mapsAfterReturnFromStation = mutableListOf<org.osmdroid.views.MapView>()
        composeRule.runOnIdle {
            collectMapViews(composeRule.activity.window.decorView, mapsAfterReturnFromStation)
        }
        assertTrue(
            "Expected previously mounted main-tab MapViews to be reused without recreation when returning from station detail",
            mapsBeforeDeepScreen.all { prev -> mapsAfterReturnFromStation.any { current -> current === prev } }
        )
    }

    @Test
    fun openingRouteDetailOnMainMapSwitchesToMapTabAndDisplaysFocusOverlay() {
        composeRule.setContent {
            TravelGoTheme {
                MainScaffold()
            }
        }

        composeRule.onNode(navTab("Tuyến")).performClick()
        composeRule.waitUntil(30_000) {
            composeRule.onAllNodesWithTag("routes-list").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Tuyến 01").performClick()
        composeRule.waitUntil(30_000) {
            composeRule.onAllNodesWithTag("route-detail").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("route-detail-open-map").assertIsDisplayed().performClick()

        composeRule.onNode(navTab("Bản đồ")).assertIsSelected()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithTag("map-focus-overlay-card").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("map-focus-overlay-card").assertIsDisplayed()
        composeRule.onNodeWithText("Tuyến 01").assertIsDisplayed()
        composeRule.onNodeWithTag("map-focus-layer-0").assertIsDisplayed().assertIsSelected()
        composeRule.onNodeWithTag("map-focus-layer-1").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("map-focus-layer-1").assertIsSelected()
        composeRule.onNodeWithTag("map-focus-layer-2").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("map-focus-layer-2").assertIsSelected()

        composeRule.onNodeWithTag("map-clear-focus-overlay").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("map-focus-overlay-card").assertDoesNotExist()
    }
}
