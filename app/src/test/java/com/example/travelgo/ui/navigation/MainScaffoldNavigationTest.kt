package com.example.travelgo.ui.navigation

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.travelgo.ui.theme.TravelGoTheme
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainScaffoldNavigationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun opensOnHomeTabWithFourFixedVietnameseTabsInOrder() {
        composeRule.setContent {
            TravelGoTheme {
                MainScaffold()
            }
        }

        val homeTab = composeRule.onNode(hasText("Trang chính") and hasClickAction())
        val mapTab = composeRule.onNode(hasText("Bản đồ") and hasClickAction())
        val routesTab = composeRule.onNode(hasText("Tuyến") and hasClickAction())
        val moreTab = composeRule.onNode(hasText("Thêm") and hasClickAction())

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

        composeRule.onNodeWithTag("screen_heading").assertTextEquals("Trang chính")
    }

    @Test
    fun switchingTabsNavigatesAllFourDestinationsAndPreservesScrollState() {
        composeRule.setContent {
            TravelGoTheme {
                MainScaffold()
            }
        }

        composeRule
            .onNodeWithTag("placeholder_list_Trang chính")
            .performScrollToNode(hasText("Mục giữ chỗ #20 · Trang chính"))
        composeRule.onNodeWithText("Mục giữ chỗ #20 · Trang chính").assertIsDisplayed()

        composeRule.onNode(hasText("Bản đồ") and hasClickAction()).performClick()
        composeRule.onNodeWithTag("screen_heading").assertTextEquals("Bản đồ")

        composeRule.onNode(hasText("Tuyến") and hasClickAction()).performClick()
        composeRule.onNodeWithTag("screen_heading").assertTextEquals("Tuyến")

        composeRule.onNode(hasText("Thêm") and hasClickAction()).performClick()
        composeRule.onNodeWithTag("screen_heading").assertTextEquals("Thêm")

        composeRule.onNode(hasText("Trang chính") and hasClickAction()).performClick()
        composeRule.onNode(hasText("Trang chính") and hasClickAction()).assertIsSelected()
        composeRule.onNodeWithText("Mục giữ chỗ #20 · Trang chính").assertIsDisplayed()

        // Chạm lại chính tab đang chọn không làm mất vị trí cuộn
        composeRule.onNode(hasText("Trang chính") and hasClickAction()).performClick()
        composeRule.onNodeWithText("Mục giữ chỗ #20 · Trang chính").assertIsDisplayed()
    }

    @Test
    fun restoresSelectedTabAcrossConfigurationChange() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent {
            TravelGoTheme {
                MainScaffold()
            }
        }

        composeRule.onNode(hasText("Tuyến") and hasClickAction()).performClick()
        composeRule.onNodeWithTag("screen_heading").assertTextEquals("Tuyến")

        restorationTester.emulateSavedInstanceStateRestore()

        composeRule.onNode(hasText("Tuyến") and hasClickAction()).assertIsSelected()
        composeRule.onNodeWithTag("screen_heading").assertTextEquals("Tuyến")
    }

    @Test
    fun switchingSystemDarkModeUpdatesDynamicColorSchemeWithoutRestart() {
        var darkMode by mutableStateOf(false)
        var capturedSurface: Color = Color.Unspecified

        composeRule.setContent {
            TravelGoTheme(darkTheme = darkMode) {
                capturedSurface = MaterialTheme.colorScheme.surface
                MainScaffold()
            }
        }

        composeRule.waitForIdle()
        val lightSurface = capturedSurface
        assertTrue("Expected light dynamic surface to have high luminance", lightSurface.luminance() > 0.5f)

        darkMode = true
        composeRule.waitForIdle()
        val darkSurface = capturedSurface

        assertNotEquals(lightSurface, darkSurface)
        assertTrue("Expected dark dynamic surface to have low luminance", darkSurface.luminance() < 0.5f)
    }
}
