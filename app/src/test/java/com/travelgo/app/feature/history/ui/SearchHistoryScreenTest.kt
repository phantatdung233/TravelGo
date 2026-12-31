package com.travelgo.app.feature.history.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.travelgo.app.core.designsystem.theme.TravelGoTheme
import com.travelgo.app.core.model.SearchHistoryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(sdk = [34], fontScale = 1.0f, application = Application::class)
class SearchHistoryScreenTest : SearchHistoryScreenChecks()

@Config(sdk = [34], fontScale = 1.3f, application = Application::class)
class SearchHistoryScreenLargeFontTest : SearchHistoryScreenChecks()

@RunWith(RobolectricTestRunner::class)
abstract class SearchHistoryScreenChecks {

    @get:Rule
    val compose = createComposeRule()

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

        // Nút xoá hết trên thanh tiêu đề là nút icon (không hiện chữ "Xoá hết" trước khi mở hộp thoại)
        compose.onNodeWithText("Xoá hết").assertDoesNotExist()
        compose.onNodeWithTag("history-clear-all")
            .assertIsDisplayed()
            .assertContentDescriptionEquals("Xoá hết")
            .performClick()
        compose.onNodeWithTag("app-dialog").assertIsDisplayed()
        compose.onNodeWithText("Xoá toàn bộ lịch sử").assertIsDisplayed()
        compose.onNodeWithTag("history-clear-all-confirm").performClick()
        assertTrue(cleared)
    }
}
