package com.example.travelgo.ui.more

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.travelgo.domain.ActiveDataSource
import com.example.travelgo.domain.DataUpdateFailureReason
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
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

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
        for (label in listOf("Phiên bản 1.0.0", "129", "4.343", "Chưa rõ ngày thu thập gốc")) {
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
    fun opensVersionFromSettingsAndReturns() {
        compose.setContent { TravelGoTheme { MainScaffold() } }
        compose.onNode(hasText("Cài đặt") and hasClickAction()).performClick()
        compose.onNodeWithTag("settings-data-version").performClick()
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithText("Bản nhúng sẵn").fetchSemanticsNodes().isNotEmpty()
        }
        for (label in listOf("Bản nhúng sẵn", "129", "4.343")) {
            compose.onNode(hasScrollAction()).performScrollToNode(hasText(label))
            compose.onNodeWithText(label).assertIsDisplayed()
        }
        compose.onNodeWithContentDescription("Quay lại").assertIsDisplayed().performClick()
        compose.onNodeWithTag("settings-list").performScrollToNode(hasText("Nguồn dữ liệu"))
        compose.onNodeWithText("Nguồn dữ liệu").assertIsDisplayed()
    }

    @Test
    fun displaysRemoteSourceShortShaAndUpdateStates() {
        val appliedAt = Instant.parse("2026-12-16T08:00:00Z").toEpochMilli()
        val expectedDate = DateTimeFormatter.ofPattern("dd/MM/yyyy")
            .format(Instant.ofEpochMilli(appliedAt).atZone(ZoneId.systemDefault()).toLocalDate())
        val manifest = DatasetManifest(
            "1.0.1", "2026-12-16T00:00:00+07:00", 623456, emptyMap(),
            DatasetCounts(129, 256, 4343, 10462)
        )
        val state = mutableStateOf(
            DataVersionUiState.Success(
                manifest = manifest,
                source = ActiveDataSource.Remote("1.0.1", appliedAt, "abcdef0123456789".repeat(4)),
                shortSha256 = "abcdef012345",
                updateStatus = UpdateCheckStatus.Idle
            )
        )
        var checks = 0
        var cancels = 0
        var dismissed = 0

        compose.setContent {
            TravelGoTheme {
                DataVersionScreen(
                    state = state.value,
                    onRetry = {},
                    onBack = {},
                    onCheckForUpdates = { checks++ },
                    onCancelUpdateCheck = { cancels++ },
                    onDismissUpdateFeedback = { dismissed++ }
                )
            }
        }

        for (label in listOf(
            "Phiên bản 1.0.1",
            "Cập nhật từ xa ($expectedDate)",
            "abcdef012345"
        )) {
            compose.onNode(hasScrollAction()).performScrollToNode(hasText(label))
            compose.onNodeWithText(label).assertIsDisplayed()
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Kiểm tra cập nhật"))
        compose.onNodeWithText("Kiểm tra cập nhật").assertIsEnabled().performClick()
        assertEquals(1, checks)

        compose.runOnIdle {
            state.value = state.value.copy(updateStatus = UpdateCheckStatus.Checking)
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Đang kiểm tra..."))
        compose.onNodeWithText("Huỷ").assertIsDisplayed().performClick()
        assertEquals(1, cancels)
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Kiểm tra cập nhật"))
        compose.onNodeWithText("Kiểm tra cập nhật").assertIsNotEnabled()

        compose.runOnIdle {
            state.value = state.value.copy(
                updateStatus = UpdateCheckStatus.Error(DataUpdateFailureReason.CHECKSUM_MISMATCH)
            )
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Cập nhật thất bại"))
        compose.onNodeWithText("Giữ nguyên bản v1.0.1").assertIsDisplayed()
        compose.onNodeWithText("Thử lại").performClick()
        assertEquals(2, checks)

        compose.runOnIdle {
            state.value = state.value.copy(updateStatus = UpdateCheckStatus.UpToDate)
        }
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("Đang dùng phiên bản dữ liệu mới nhất")
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Đang dùng phiên bản dữ liệu mới nhất").assertIsDisplayed()
    }
}
