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

        // Success with remote label & short SHA-256
        for (label in listOf(
            "Phiên bản 1.0.1",
            "Cập nhật từ xa ($expectedDate)",
            "Mã kiểm tra gói (SHA-256) abcdef012345"
        )) {
            compose.onNode(hasScrollAction()).performScrollToNode(hasText(label))
            compose.onNodeWithText(label).assertIsDisplayed()
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Kiểm tra cập nhật"))
        compose.onNodeWithText("Kiểm tra cập nhật").assertIsEnabled().performClick()
        assertEquals(1, checks)

        // Checking state keeps data visible, shows progress + cancel, disables CTA
        compose.runOnIdle {
            state.value = state.value.copy(updateStatus = UpdateCheckStatus.Checking)
        }
        compose.onNode(SemanticsMatcher.keyIsDefined(
            androidx.compose.ui.semantics.SemanticsProperties.ProgressBarRangeInfo
        )).assertIsDisplayed()
        compose.onNodeWithText("Huỷ").assertIsDisplayed().performClick()
        assertEquals(1, cancels)
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Kiểm tra cập nhật"))
        compose.onNodeWithText("Kiểm tra cập nhật").assertIsNotEnabled()

        // Error state shows message & retry while keeping previous version card
        compose.runOnIdle {
            state.value = state.value.copy(
                updateStatus = UpdateCheckStatus.Error(DataUpdateFailureReason.CHECKSUM_MISMATCH)
            )
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Thử lại"))
        compose.onNodeWithText(
            "Mã kiểm tra SHA-256 không khớp. Đã từ chối gói mới và giữ nguyên bản dữ liệu hiện tại."
        ).assertIsDisplayed()
        compose.onNodeWithText("Thử lại").performClick()
        assertEquals(2, checks)
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Phiên bản 1.0.1"))
        compose.onNodeWithText("Phiên bản 1.0.1").assertIsDisplayed()

        // UpToDate shows snackbar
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
