package com.travelgo.app.feature.dataupdate.ui

import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import com.travelgo.app.core.designsystem.theme.TravelGoTheme
import com.travelgo.app.core.model.ActiveDataSource
import com.travelgo.app.core.model.DataUpdateFailureReason
import com.travelgo.app.core.model.DatasetCounts
import com.travelgo.app.core.model.DatasetManifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Config(sdk = [34], fontScale = 1.0f, application = Application::class)
class DataVersionScreenTest : DataVersionScreenChecks()

@Config(sdk = [34], fontScale = 1.3f, application = Application::class)
class DataVersionLargeFontScreenTest : DataVersionScreenChecks()

@RunWith(RobolectricTestRunner::class)
abstract class DataVersionScreenChecks {
    @get:Rule val compose = createComposeRule()

    @Test
    fun displaysAllStatesAndRetryAndBack() {
        val state = mutableStateOf<DataVersionUiState>(DataVersionUiState.Loading)
        var retries = 0
        var wentBack = false
        compose.setContent {
            TravelGoTheme {
                DataVersionScreen(
                    state = state.value,
                    onRetry = { retries++ },
                    onBack = { wentBack = true }
                )
            }
        }
        compose.onNode(
            SemanticsMatcher.keyIsDefined(
                androidx.compose.ui.semantics.SemanticsProperties.ProgressBarRangeInfo
            )
        ).assertIsDisplayed()
        compose.runOnIdle { state.value = DataVersionUiState.Empty }
        compose.onNodeWithText("Chưa có dữ liệu nền").assertIsDisplayed()
        compose.runOnIdle { state.value = DataVersionUiState.Error }
        compose.onNodeWithText("Thử lại").performClick()
        assertEquals(1, retries)
        compose.runOnIdle {
            state.value = DataVersionUiState.Success(
                DatasetManifest(
                    "1.0.0", "2026-11-29T00:00:00+07:00", 3931878, emptyMap(),
                    DatasetCounts(118, 236, 4279, 9888)
                )
            )
        }
        for (label in listOf("Phiên bản 1.0.0", "Chưa đồng bộ dữ liệu", "118", "4.279", "Chưa rõ ngày thu thập gốc")) {
            compose.onNode(hasScrollAction()).performScrollToNode(hasText(label))
            compose.onNodeWithText(label).assertIsDisplayed()
        }
        compose.onNodeWithText("© OpenStreetMap contributors").assertDoesNotExist()
        compose.onNodeWithContentDescription("Quay lại").assertIsDisplayed().performClick()
        assertTrue(wentBack)
    }

    @Test
    fun blankCollectionDateShowsFallback() {
        val collectedAt = mutableStateOf("")
        compose.setContent {
            TravelGoTheme {
                DataVersionScreen(
                    state = DataVersionUiState.Success(
                        DatasetManifest(
                            "1.0.0", "2026-11-29", 0, emptyMap(),
                            DatasetCounts(118, 236, 4279, 9888),
                            collectedAt = collectedAt.value
                        )
                    ),
                    onRetry = {},
                    onBack = {}
                )
            }
        }
        for (date in listOf("", "   ")) {
            compose.runOnIdle { collectedAt.value = date }
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("Chưa rõ ngày thu thập gốc"))
            compose.onNodeWithText("Chưa rõ ngày thu thập gốc").assertIsDisplayed()
        }
    }

    @Test
    fun displaysRemoteSourceShortShaAndUpdateStates() {
        val appliedAt = Instant.parse("2026-12-16T08:00:00Z").toEpochMilli()
        val expectedDate = DateTimeFormatter.ofPattern("dd/MM/yyyy")
            .format(Instant.ofEpochMilli(appliedAt).atZone(ZoneId.systemDefault()).toLocalDate())
        val manifest = DatasetManifest(
            "1.0.1", "2026-12-16T00:00:00+07:00", 623456, emptyMap(),
            DatasetCounts(118, 236, 4279, 9888)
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
            "Đã đồng bộ ($expectedDate)",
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

    @Test
    fun displaysDebugServerEndpointCardOnlyInDebugBuilds() {
        val manifest = DatasetManifest(
            "1.0.0", "2026-12-16T00:00:00+07:00", 623456, emptyMap(),
            DatasetCounts(118, 236, 4279, 9888)
        )
        val isDebug = mutableStateOf(true)
        var savedUrl: String? = null
        var resetCount = 0

        compose.setContent {
            TravelGoTheme {
                DataVersionScreen(
                    state = DataVersionUiState.Success(manifest = manifest),
                    onRetry = {},
                    onBack = {},
                    isDebugBuild = isDebug.value,
                    serverEndpointState = DebugServerEndpointUiState(
                        currentBaseUrl = "http://10.0.2.2:3001",
                        defaultBaseUrl = "http://10.0.2.2:3001"
                    ),
                    onSaveServerUrl = { savedUrl = it },
                    onResetServerUrl = { resetCount++ }
                )
            }
        }

        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("debug-server-card"))
        compose.onNodeWithText("Địa chỉ máy chủ (Debug)").assertIsDisplayed()
        compose.onNodeWithTag("debug-server-url-input").performTextReplacement("http://192.168.1.10:3001")
        compose.onNodeWithTag("debug-server-url-save").performClick()
        assertEquals("http://192.168.1.10:3001", savedUrl)
        compose.onNodeWithTag("debug-server-url-reset").performClick()
        assertEquals(1, resetCount)

        compose.runOnIdle { isDebug.value = false }
        compose.onNodeWithTag("debug-server-card").assertDoesNotExist()
    }

    @Test
    fun resetClearsUnsavedDraftTextEvenWhenCurrentEqualsDefault() {
        val manifest = DatasetManifest(
            "1.0.0", "2026-12-31T00:00:00+07:00", 623456, emptyMap(),
            DatasetCounts(118, 236, 4279, 9888)
        )
        var resetCount = 0

        compose.setContent {
            TravelGoTheme {
                DataVersionScreen(
                    state = DataVersionUiState.Success(manifest = manifest),
                    onRetry = {},
                    onBack = {},
                    isDebugBuild = true,
                    serverEndpointState = DebugServerEndpointUiState(
                        currentBaseUrl = "http://10.0.2.2:3001",
                        defaultBaseUrl = "http://10.0.2.2:3001"
                    ),
                    onResetServerUrl = { resetCount++ }
                )
            }
        }

        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("debug-server-card"))
        compose.onNodeWithTag("debug-server-url-input").performTextReplacement("invalid-unsaved-url")
        compose.onNodeWithTag("debug-server-url-input").assertTextContains("invalid-unsaved-url")

        compose.onNodeWithTag("debug-server-url-reset").performClick()
        assertEquals(1, resetCount)
        compose.onNodeWithTag("debug-server-url-input").assertTextContains("http://10.0.2.2:3001")
    }

    @Test
    fun formatReleasedAtHandlesPlus07OffsetAcrossApiLevels() {
        assertEquals("31/12/2026", formatReleasedAt("2026-12-31T00:00:00+07:00"))
        assertEquals("31/12/2026", formatReleasedAt("2026-12-30T17:00:00Z"))
        assertEquals("2026-11-29", formatReleasedAt("2026-11-29"))
    }
}
