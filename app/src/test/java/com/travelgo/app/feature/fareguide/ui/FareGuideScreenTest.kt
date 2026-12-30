package com.travelgo.app.feature.fareguide.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.travelgo.app.core.designsystem.theme.TravelGoTheme
import com.travelgo.app.feature.fareguide.domain.FareGuideSummary
import com.travelgo.app.feature.fareguide.domain.FareTierSummary
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(sdk = [34], fontScale = 1.0f, application = Application::class)
class FareGuideScreenTest : FareGuideScreenChecks()

@Config(sdk = [34], fontScale = 1.3f, application = Application::class)
class FareGuideScreenLargeFontTest : FareGuideScreenChecks()

@RunWith(RobolectricTestRunner::class)
abstract class FareGuideScreenChecks {

    @get:Rule
    val compose = createComposeRule()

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
