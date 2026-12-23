package com.example.travelgo.debug

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import com.example.travelgo.debug.walk.DebugWalkScreen
import com.example.travelgo.debug.walk.DebugWalkScreenState
import com.example.travelgo.debug.walk.DebugWalkUiState
import com.example.travelgo.domain.WalkErrorKind
import com.example.travelgo.domain.WalkResult
import com.example.travelgo.domain.WalkSource
import com.example.travelgo.domain.WarmFailure
import com.example.travelgo.domain.WarmReport
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.ui.theme.TravelGoTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
class DebugWalkScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private fun render(state: DebugWalkScreenState, fontScale: Float = 1.0f) {
        rule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, fontScale = fontScale)
            ) {
                TravelGoTheme {
                    DebugWalkScreen(
                        state = state,
                        onFromLatChange = {},
                        onFromLngChange = {},
                        onToLatChange = {},
                        onToLngChange = {},
                        onMeasure = {},
                        onWarm = {},
                        onPresetSelect = { _, _ -> },
                        onBack = {},
                        mapContent = { _, polyline, modifier ->
                            Box(modifier) {
                                Text("Map:${polyline.role}:${polyline.dashed}:${polyline.points.size}")
                            }
                        }
                    )
                }
            }
        }
    }

    @Test
    fun emptyStateDisablesMeasureButtonAtDefaultAndLargeFont() {
        render(DebugWalkScreenState(), fontScale = 1.0f)
        rule.onNodeWithTag("debug_walk_measure_button").assertIsNotEnabled()
        rule.onNodeWithText("Chưa đủ toạ độ").assertIsDisplayed()
    }

    @Test
    fun emptyStateLargeFontStillDisplaysPrimaryControls() {
        render(DebugWalkScreenState(), fontScale = 1.3f)
        rule.onNodeWithTag("debug_walk_measure_button").assertIsNotEnabled()
        rule.onNodeWithTag("debug_walk_warm_button").assertIsEnabled()
        rule.onNodeWithText("Chưa đủ toạ độ").assertIsDisplayed()
    }

    @Test
    fun loadingStateShowsProgressIndicator() {
        render(
            DebugWalkScreenState(
                fromLat = "10.7721",
                fromLng = "106.6983",
                toLat = "10.7695",
                toLng = "106.6929",
                routeState = DebugWalkUiState.Loading("Đang đo đường đi bộ...")
            )
        )
        rule.onNodeWithTag("debug_walk_loading").assertIsDisplayed()
        rule.onNodeWithTag("debug_walk_measure_button").assertIsNotEnabled()
        rule.onNodeWithTag("debug_walk_warm_button").assertIsNotEnabled()
    }

    @Test
    fun errorStateShowsKindAndLatency() {
        render(
            DebugWalkScreenState(
                fromLat = "10.7721",
                fromLng = "106.6983",
                toLat = "10.7695",
                toLng = "106.6929",
                routeState = DebugWalkUiState.Error(
                    kind = WalkErrorKind.NoRoute,
                    message = "Không tìm thấy đường đi bộ phù hợp cho cặp toạ độ này.",
                    latencyMs = 240L
                )
            ),
            fontScale = 1.3f
        )
        rule.onNodeWithText("Lỗi: NoRoute").assertIsDisplayed()
        rule.onNodeWithText("Độ trễ: 240 ms").assertIsDisplayed()
    }

    @Test
    fun successStateShowsMetricsDashedWalkingMapAndWarmReportAtLargeFont() {
        val origin = LatLng(10.7721, 106.6983)
        val destination = LatLng(10.7695, 106.6929)
        render(
            DebugWalkScreenState(
                fromLat = "10.7721",
                fromLng = "106.6983",
                toLat = "10.7695",
                toLng = "106.6929",
                routeState = DebugWalkUiState.Success(
                    result = WalkResult.Ok(
                        geometry = listOf(origin, LatLng(10.7710, 106.6950), destination),
                        distanceMeters = 835.0,
                        durationSeconds = 620,
                        source = WalkSource.Cache,
                        retrievedAt = 1_000L
                    ),
                    latencyMs = 12L
                ),
                warmReport = WarmReport(
                    succeeded = 9,
                    failed = listOf(WarmFailure(origin, destination, WalkErrorKind.Server))
                ),
                warmLatencyMs = 1250L
            ),
            fontScale = 1.3f
        )
        rule.onNodeWithTag("debug_walk_measure_button").assertIsEnabled()
        rule.onNode(hasScrollAction()).performScrollToNode(hasText("Khoảng cách: 835 m"))
        rule.onNodeWithText("Khoảng cách: 835 m").assertIsDisplayed()
        rule.onNodeWithText("Thời gian: 620 giây").assertIsDisplayed()
        rule.onNodeWithText("Nguồn: Cache").assertIsDisplayed()
        rule.onNodeWithText("Độ trễ: 12 ms").assertIsDisplayed()
        rule.onNode(hasScrollAction()).performScrollToNode(hasText("Map:Walking:true:3"))
        rule.onNodeWithText("Map:Walking:true:3").assertIsDisplayed()
        rule.onNode(hasScrollAction()).performScrollToNode(hasText("Báo cáo WarmReport"))
        rule.onNodeWithText("Thành công: 9 cặp").assertIsDisplayed()
        rule.onNodeWithText("Thất bại: 1 cặp").assertIsDisplayed()
    }
}
