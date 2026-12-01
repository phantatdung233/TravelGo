package com.example.travelgo.ui.more

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.travelgo.domain.model.DatasetCounts
import com.example.travelgo.domain.model.DatasetManifest
import com.example.travelgo.ui.navigation.MainScaffold
import com.example.travelgo.ui.theme.TravelGoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(sdk = [34], fontScale = 1.0f)
class DataVersionScreenTest : DataVersionScreenChecks()

@Config(sdk = [34], fontScale = 1.3f)
class DataVersionLargeFontScreenTest : DataVersionScreenChecks()

@RunWith(RobolectricTestRunner::class)
abstract class DataVersionScreenChecks {
    @get:Rule val compose = createComposeRule()

    @Test
    fun displaysAllStatesAndRetry() {
        val state = mutableStateOf<DataVersionUiState>(DataVersionUiState.Loading)
        var retries = 0
        compose.setContent {
            TravelGoTheme { DataVersionScreen(state.value, { retries++ }, {}) }
        }
        compose.onNode(SemanticsMatcher.keyIsDefined(
            androidx.compose.ui.semantics.SemanticsProperties.ProgressBarRangeInfo
        )).assertIsDisplayed()
        compose.runOnIdle { state.value = DataVersionUiState.Empty }
        compose.onNodeWithText("Chưa có dữ liệu nền").assertIsDisplayed()
        compose.runOnIdle { state.value = DataVersionUiState.Error }
        compose.onNodeWithText("Thử lại").performClick()
        assertEquals(1, retries)
        compose.runOnIdle {
            state.value = DataVersionUiState.Success(DatasetManifest(
                "1.0.0", "2026-11-29T00:00:00+07:00", 3931878, emptyMap(),
                DatasetCounts(129, 256, 4343, 10462)
            ))
        }
        for (label in listOf("Phiên bản 1.0.0", "129 Tuyến", "256 Chiều tuyến",
            "4.343 Trạm", "10.462 Lượt trạm", "Chưa rõ ngày thu thập gốc")) {
            compose.onNode(hasScrollAction()).performScrollToNode(hasText(label))
            compose.onNodeWithText(label).assertIsDisplayed()
        }
    }


    @Test
    fun blankCollectionDateShowsFallback() {
        val collectedAt = mutableStateOf("")
        compose.setContent {
            TravelGoTheme {
                DataVersionScreen(DataVersionUiState.Success(DatasetManifest(
                    "1.0.0", "2026-11-29", 0, emptyMap(),
                    DatasetCounts(129, 256, 4343, 10462),
                    collectedAt = collectedAt.value
                )), {}, {})
            }
        }
        for (date in listOf("", "   ")) {
            compose.runOnIdle { collectedAt.value = date }
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("Chưa rõ ngày thu thập gốc"))
            compose.onNodeWithText("Chưa rõ ngày thu thập gốc").assertIsDisplayed()
        }
    }

    @Test
    fun opensVersionFromMoreAndReturns() {
        compose.setContent { TravelGoTheme { MainScaffold() } }
        compose.onNode(hasText("Thêm") and hasClickAction()).performClick()
        compose.onNodeWithText("Phiên bản dữ liệu").performClick()
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithText("Bản nhúng sẵn").fetchSemanticsNodes().isNotEmpty()
        }
        for (label in listOf("Bản nhúng sẵn", "129 Tuyến", "256 Chiều tuyến",
            "4.343 Trạm", "10.462 Lượt trạm")) {
            compose.onNode(hasScrollAction()).performScrollToNode(hasText(label))
            compose.onNodeWithText(label).assertIsDisplayed()
        }
        compose.onNodeWithContentDescription("Quay lại").assertIsDisplayed().performClick()
        compose.onNodeWithText("Nguồn dữ liệu").assertIsDisplayed()
    }
}
