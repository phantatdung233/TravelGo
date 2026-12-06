package com.example.travelgo.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.example.travelgo.ui.navigation.MainScaffold
import com.example.travelgo.ui.theme.TravelGoTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(sdk = [34], fontScale = 1.0f)
class HomeScreenTest : HomeScreenChecks()

@Config(sdk = [34], fontScale = 1.3f)
class HomeScreenLargeFontTest : HomeScreenChecks()

@RunWith(RobolectricTestRunner::class)
abstract class HomeScreenChecks {
    @get:Rule val compose = createComposeRule()

    @Test fun previewAndNearbyShortcutOpenMapTab() {
        compose.setContent { TravelGoTheme { MainScaffold() } }
        compose.onNodeWithText("TravelGo").assertIsDisplayed()
        compose.onNodeWithTag("home-map-preview").assertHeightIsEqualTo(200.dp)
        compose.onNodeWithText("© OpenStreetMap contributors").assertIsDisplayed()
        compose.onNodeWithTag("home-map-preview").performTouchInput { click(center) }
        val mapTab = compose.onNode(hasText("Bản đồ") and isSelectable())
        mapTab.assertIsSelected()
        compose.onNode(hasText("Trang chính") and isSelectable()).performClick()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Trạm gần tôi"))
        compose.onNodeWithText("Trạm gần tôi").performClick()
        mapTab.assertIsSelected()
    }

    @Test fun swipeFromPreviewScrollsToLastShortcut() {
        compose.setContent {
            TravelGoTheme {
                Box(Modifier.height(350.dp)) {
                    HomeScreen(HomeUiState(initializing = false), {}, {}, {}, {})
                }
            }
        }
        compose.onNodeWithTag("home-map-preview").performTouchInput {
            swipe(Offset(center.x, center.y + 40f), Offset(center.x, center.y - 180f))
        }
        compose.onNodeWithText("Trạm gần tôi").assertIsDisplayed()
    }

    @Test fun tileErrorKeepsAttributionAndShortcuts() {
        compose.setContent {
            TravelGoTheme {
                HomeScreen(HomeUiState(initializing = false, tileError = true), {}, {}, {}, {})
            }
        }
        compose.onNodeWithText("Không tải được bản đồ.").assertIsDisplayed()
        compose.onNodeWithText("© OpenStreetMap contributors").assertIsDisplayed()
        compose.onNodeWithText("Trạm gần tôi").performScrollTo().assertIsDisplayed()
    }
}
