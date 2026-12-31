package com.travelgo.app.feature.settings.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.travelgo.app.core.designsystem.theme.TravelGoTheme
import com.travelgo.app.core.model.DataUpdateSummary
import com.travelgo.app.core.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(sdk = [34], fontScale = 1.0f, application = Application::class)
class SettingsScreenTest : SettingsScreenChecks()

@Config(sdk = [34], fontScale = 1.3f, application = Application::class)
class SettingsScreenLargeFontTest : SettingsScreenChecks()

@RunWith(RobolectricTestRunner::class)
abstract class SettingsScreenChecks {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun settingsSwitchesThemeModeDisplaysSummaryAndTriggersNavigationCallbacks() {
        var currentTheme by mutableStateOf(ThemeMode.SYSTEM)
        var openedDataVersion = false
        var openedHistory = false
        var openedGuide = false

        compose.setContent {
            TravelGoTheme(themeMode = currentTheme) {
                SettingsScreen(
                    onDataVersion = { openedDataVersion = true },
                    onSearchHistory = { openedHistory = true },
                    onFareGuide = { openedGuide = true },
                    themeMode = currentTheme,
                    onThemeModeChange = { currentTheme = it },
                    dataVersionSummary = DataUpdateSummary(
                        version = "1.0.2",
                        datasetSummary = "118 tuyến, 4.279 trạm"
                    )
                )
            }
        }

        val list = compose.onNodeWithTag("settings-list")
        compose.onNodeWithText("Cài đặt").assertIsDisplayed()
        compose.onNodeWithText("Dữ liệu tuyến ngoại tuyến").assertIsDisplayed()
        compose.onNodeWithText("v1.0.2").assertIsDisplayed()
        compose.onNodeWithTag("settings-data-version").performClick()
        assertTrue(openedDataVersion)

        compose.onNodeWithTag("settings-favorites").assertDoesNotExist()
        compose.onNodeWithText("Địa điểm yêu thích").assertDoesNotExist()

        list.performScrollToNode(hasTestTag("settings-search-history"))
        compose.onNodeWithTag("settings-search-history").performClick()
        assertTrue(openedHistory)

        list.performScrollToNode(hasTestTag("settings-fare-guide"))
        compose.onNodeWithText("Hướng dẫn sử dụng").assertIsDisplayed()
        compose.onNodeWithText("Giá vé & hướng dẫn đi buýt").assertDoesNotExist()
        compose.onNodeWithTag("settings-fare-guide").performClick()
        assertTrue(openedGuide)

        list.performScrollToNode(hasTestTag("settings-theme"))
        compose.onNodeWithTag("settings-theme").performClick()
        compose.onNodeWithTag("app-dialog").assertIsDisplayed()
        compose.onNodeWithText("Tối").performClick()
        assertEquals(ThemeMode.DARK, currentTheme)

        list.performScrollToNode(hasText("Giới thiệu TravelGo"))
        compose.onNodeWithText("Giới thiệu TravelGo").performClick()
        compose.onNodeWithTag("app-dialog").assertIsDisplayed()
        compose.onNodeWithText("Đóng").performClick()

        compose.onNodeWithText("Nguồn dữ liệu").assertDoesNotExist()
        compose.onNodeWithText("Ghi công OpenStreetMap").assertDoesNotExist()
        compose.onNodeWithText("© OpenStreetMap contributors", substring = true).assertDoesNotExist()
    }
}
