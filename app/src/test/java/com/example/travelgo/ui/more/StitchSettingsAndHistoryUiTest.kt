package com.example.travelgo.ui.more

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
import com.example.travelgo.domain.FareGuideSummary
import com.example.travelgo.domain.FareTierSummary
import com.example.travelgo.domain.SearchHistoryEntry
import com.example.travelgo.domain.ThemeMode
import com.example.travelgo.ui.theme.TravelGoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(sdk = [34], fontScale = 1.0f)
class StitchSettingsAndHistoryUiTest : StitchSettingsAndHistoryChecks()

@Config(sdk = [34], fontScale = 1.3f)
class StitchSettingsAndHistoryLargeFontUiTest : StitchSettingsAndHistoryChecks()

@RunWith(RobolectricTestRunner::class)
abstract class StitchSettingsAndHistoryChecks {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun settingsSwitchesThemeModeAndTriggersNavigationCallbacks() {
        var currentTheme by mutableStateOf(ThemeMode.SYSTEM)
        var openedHistory = false
        var openedGuide = false

        compose.setContent {
            TravelGoTheme(themeMode = currentTheme) {
                MoreScreen(
                    onDataVersion = {},
                    onFavorites = {},
                    onSearchHistory = { openedHistory = true },
                    onFareGuide = { openedGuide = true },
                    themeMode = currentTheme,
                    onThemeModeChange = { currentTheme = it }
                )
            }
        }

        val list = compose.onNodeWithTag("settings-list")
        compose.onNodeWithText("Cài đặt").assertIsDisplayed()
        compose.onNodeWithText("Dữ liệu tuyến ngoại tuyến").assertIsDisplayed()

        list.performScrollToNode(hasTestTag("settings-search-history"))
        compose.onNodeWithTag("settings-search-history").performClick()
        assertTrue(openedHistory)

        list.performScrollToNode(hasTestTag("settings-fare-guide"))
        compose.onNodeWithTag("settings-fare-guide").performClick()
        assertTrue(openedGuide)

        list.performScrollToNode(hasTestTag("settings-theme"))
        compose.onNodeWithTag("settings-theme").performClick()
        compose.onNodeWithTag("stitch-dialog").assertIsDisplayed()
        compose.onNodeWithText("Tối").performClick()
        assertEquals(ThemeMode.DARK, currentTheme)

        list.performScrollToNode(hasText("Giới thiệu TravelGo"))
        compose.onNodeWithText("Giới thiệu TravelGo").performClick()
        compose.onNodeWithTag("stitch-dialog").assertIsDisplayed()
        compose.onNodeWithText("Đóng").performClick()
    }

    @Test
    fun searchHistoryShowsAllFourStatesAndHandlesDeleteAndClear() {
        var state by mutableStateOf<SearchHistoryUiState>(SearchHistoryUiState.Loading)
        var selectedId = -1L
        var deletedId = -1L
        var cleared = false
        var retried = false

        compose.setContent {
            TravelGoTheme {
                SearchHistoryScreen(
                    state = state,
                    onBack = {},
                    onSelectEntry = { selectedId = it.id },
                    onDeleteEntry = { deletedId = it },
                    onClearAll = { cleared = true },
                    onRetry = { retried = true }
                )
            }
        }

        compose.onNodeWithTag("history-loading").assertIsDisplayed()

        compose.runOnIdle { state = SearchHistoryUiState.Empty }
        compose.onNodeWithTag("history-empty").assertIsDisplayed()

        compose.runOnIdle { state = SearchHistoryUiState.Error("Lỗi đọc lịch sử") }
        compose.onNodeWithText("Thử lại").performClick()
        assertTrue(retried)

        val entry = SearchHistoryEntry(
            id = 7L,
            originName = "Chợ Bến Thành",
            originLat = 10.772,
            originLng = 106.698,
            destinationName = "ĐH Quốc Gia TP.HCM",
            destinationLat = 10.870,
            destinationLng = 106.803,
            searchedAtMillis = 1_767_000_000_000L
        )
        compose.runOnIdle { state = SearchHistoryUiState.Success(listOf(entry)) }
        compose.onNodeWithTag("history-item-7").assertIsDisplayed().performClick()
        assertEquals(7L, selectedId)

        compose.onNodeWithTag("history-delete-7").performClick()
        assertEquals(7L, deletedId)

        compose.onNodeWithTag("history-clear-all").performClick()
        compose.onNodeWithTag("stitch-dialog").assertIsDisplayed()
        compose.onNodeWithText("Xoá toàn bộ lịch sử").assertIsDisplayed()
        compose.onNodeWithTag("history-clear-all-confirm").performClick()
        assertTrue(cleared)
    }

    @Test
    fun fareGuideShowsAllFourStatesAndRealTierData() {
        var state by mutableStateOf<FareGuideUiState>(FareGuideUiState.Loading)
        var retried = false

        compose.setContent {
            TravelGoTheme {
                FareGuideScreen(
                    state = state,
                    onBack = {},
                    onRetry = { retried = true }
                )
            }
        }

        compose.onNodeWithTag("fare-guide-loading").assertIsDisplayed()

        compose.runOnIdle { state = FareGuideUiState.Empty }
        compose.onNodeWithText("Chưa có dữ liệu biểu giá").assertIsDisplayed()

        compose.runOnIdle { state = FareGuideUiState.Error }
        compose.onNodeWithText("Thử lại").performClick()
        assertTrue(retried)

        val summary = FareGuideSummary(
            totalRoutes = 118,
            subsidized = FareTierSummary(95, 5000, 7000),
            nonSubsidized = FareTierSummary(23, 10000, 40000),
            vinBus = FareTierSummary(1, 7000, 7000)
        )
        compose.runOnIdle { state = FareGuideUiState.Success(summary) }
        compose.onNodeWithText("Tuyến có trợ giá").assertIsDisplayed()
        compose.onNodeWithText("5.000đ – 7.000đ").assertIsDisplayed()
        compose.onNodeWithText("VinBus").assertIsDisplayed()
    }
}
