package com.travelgo.app.feature.dataupdate.ui

import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.travelgo.app.core.designsystem.theme.TravelGoTheme
import com.travelgo.app.core.model.DataUpdateFailureReason
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(sdk = [34], fontScale = 1.0f, application = Application::class)
class InitialSyncScreenTest : InitialSyncScreenChecks()

@Config(sdk = [34], fontScale = 1.3f, application = Application::class)
class InitialSyncLargeFontScreenTest : InitialSyncScreenChecks()

@RunWith(RobolectricTestRunner::class)
abstract class InitialSyncScreenChecks {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun displaysLoadingErrorRetryAndDebugServerOverride() {
        val state = mutableStateOf(
            InitialSyncUiState(
                status = InitialSyncStatus.Syncing,
                serverBaseUrl = "http://10.0.2.2:3001",
                defaultServerBaseUrl = "http://10.0.2.2:3001",
                isDebugBuild = true
            )
        )
        var retries = 0
        var updatedUrl: String? = null
        var resets = 0

        compose.setContent {
            TravelGoTheme {
                InitialSyncScreen(
                    state = state.value,
                    onRetry = { retries++ },
                    onUpdateServerUrl = { updatedUrl = it },
                    onResetServerUrl = { resets++ }
                )
            }
        }

        // Loading state
        compose.onNodeWithTag("initial-sync-logo").assertIsDisplayed()
        compose.onNodeWithText("TravelGo").assertIsDisplayed()
        compose.onNodeWithText("Xe buýt thông minh TP.HCM").assertIsDisplayed()
        compose.onNodeWithText("Đang tải bộ dữ liệu xe buýt...").assertIsDisplayed()
        compose.onNodeWithTag("initial-sync-version").assertIsDisplayed()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
            .assertIsDisplayed()

        // Network failure state + Retry CTA + Debug server URL override
        compose.runOnIdle {
            state.value = state.value.copy(
                status = InitialSyncStatus.Failed(
                    reason = DataUpdateFailureReason.NETWORK_OR_TIMEOUT,
                    message = initialSyncFailureMessage(DataUpdateFailureReason.NETWORK_OR_TIMEOUT)
                )
            )
        }
        compose.onNodeWithText("Không thể kết nối máy chủ").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("initial-sync-retry").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1, retries)

        compose.onNodeWithTag("debug-server-url-input").performScrollTo().assertIsDisplayed()
            .performTextReplacement("http://192.168.1.55:3001")
        compose.onNodeWithTag("debug-server-url-save").performScrollTo().performClick()
        assertEquals("http://192.168.1.55:3001", updatedUrl)

        compose.onNodeWithTag("debug-server-url-reset").performScrollTo().performClick()
        assertEquals(1, resets)

        // Checksum failure distinguishes server/checksum error & release mode hides debug server card
        compose.runOnIdle {
            state.value = state.value.copy(
                isDebugBuild = false,
                status = InitialSyncStatus.Failed(
                    reason = DataUpdateFailureReason.CHECKSUM_MISMATCH,
                    message = initialSyncFailureMessage(DataUpdateFailureReason.CHECKSUM_MISMATCH)
                )
            )
        }
        compose.onNodeWithText("Không thể đồng bộ dữ liệu").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("SHA-256", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("debug-server-url-input").assertDoesNotExist()
    }
}
