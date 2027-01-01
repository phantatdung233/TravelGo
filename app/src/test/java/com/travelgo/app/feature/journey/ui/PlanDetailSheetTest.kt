package com.travelgo.app.feature.journey.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.travelgo.app.core.designsystem.map.MapFocusOverlay
import com.travelgo.app.core.designsystem.map.MapMarkerRole
import com.travelgo.app.core.designsystem.theme.TravelGoTheme
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.PlaceSource
import com.travelgo.app.core.model.RouteDirection
import com.travelgo.app.core.model.ShapeSegment
import com.travelgo.app.core.model.Stop
import com.travelgo.app.core.model.StopVisit
import com.travelgo.app.feature.journey.domain.Leg
import com.travelgo.app.feature.journey.domain.Plan
import com.travelgo.app.feature.journey.domain.PlanFare
import com.travelgo.app.feature.journey.domain.PlanOverlayMapper
import com.travelgo.app.feature.journey.domain.PlanTimelineMapper
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(sdk = [34], fontScale = 1.0f, application = Application::class)
class PlanDetailSheetTest : PlanDetailSheetChecks()

@Config(sdk = [34], fontScale = 1.3f, application = Application::class)
class PlanDetailSheetLargeFontTest : PlanDetailSheetChecks()

@RunWith(RobolectricTestRunner::class)
abstract class PlanDetailSheetChecks {

    @get:Rule
    val compose = createComposeRule()

    private val pO = LatLng(10.770, 106.696)
    private val pA = LatLng(10.772, 106.698)
    private val pB = LatLng(10.780, 106.706)
    private val pB2 = LatLng(10.781, 106.707)
    private val pC = LatLng(10.790, 106.716)
    private val pD = LatLng(10.792, 106.718)

    private val stopA = Stop(1, "Bến Thành — Trung tâm Quận 1", "Q1", pA, "ben thanh")
    private val stopB = Stop(2, "Thị Nghè Bình Thạnh", "Bình Thạnh", pB, "thi nghe")
    private val stopB2 = Stop(3, "Cầu Thị Nghè Hướng Thủ Đức", "Bình Thạnh", pB2, "cau thi nghe")
    private val stopC = Stop(4, "Khu Du Lịch Văn Hoá Suối Tiên Rất Dài", "Thủ Đức", pC, "suoi tien")
    private val stopsById = listOf(stopA, stopB, stopB2, stopC).associateBy { it.id }

    private val directionsById = listOf(
        RouteDirection(
            "1-0", 1, 0, "",
            listOf(
                StopVisit(1, 1, ShapeSegment(emptyList(), 0.0)),
                StopVisit(2, 2, ShapeSegment(listOf(pA, pB), 1200.0)),
                StopVisit(4, 3, ShapeSegment(listOf(pB, pC), 1500.0))
            )
        ),
        RouteDirection(
            "2-0", 2, 0, "",
            listOf(
                StopVisit(2, 1, ShapeSegment(emptyList(), 0.0)),
                StopVisit(4, 2, ShapeSegment(listOf(pB, pC), 1400.0))
            )
        ),
        RouteDirection(
            "3-0", 3, 0, "",
            listOf(
                StopVisit(3, 1, ShapeSegment(emptyList(), 0.0)),
                StopVisit(4, 2, ShapeSegment(listOf(pB2, pC), 1300.0))
            )
        )
    ).associateBy { it.id }

    private val routeNumbers = mapOf(1 to "01", 2 to "19", 3 to "53")
    private val origin = PlacePoint("Nhà tôi", pO.latitude, pO.longitude, PlaceSource.Favorite)
    private val destination = PlacePoint("Cổng Suối Tiên", pD.latitude, pD.longitude, PlaceSource.Station)

    private fun normalFare(count: Int) = PlanFare(
        totalAmountVnd = 7000 * count,
        legFaresVnd = List(count) { 7000 }
    )

    @Test
    fun directPlanMapDetailShowsMapTimelineAndNoFakeTrackingButton() {
        val plan = Plan(
            legs = listOf(
                Leg.Walk(pO, pA, listOf(pO, pA), 180.0, 130),
                Leg.Ride(1, "1-0", 1, 4, 2, listOf(pA, pB, pC), fareVnd = 7000, seconds = 600, waitSeconds = 180, distanceMeters = 2700.0),
                Leg.Walk(pC, pD, listOf(pC, pD), 120.0, 90)
            ),
            totalSeconds = 1000,
            transferCount = 0,
            walkMeters = 300.0,
            fare = normalFare(1)
        )
        val timeline = PlanTimelineMapper.map(plan, destination, stopsById, routeNumbers)
        val overlay = PlanOverlayMapper.map(plan, origin, destination, stopsById, directionsById)
        var backPressed = false

        compose.setContent {
            TravelGoTheme {
                PlanMapDetailScreen(
                    timeline = timeline,
                    overlay = overlay,
                    myLocation = null,
                    onBack = { backPressed = true },
                    planMapContent = { _, modifier -> Box(modifier) { Text("Map Preview") } }
                )
            }
        }

        val list = compose.onNodeWithTag("plan-detail-list")
        compose.onNodeWithText("01").assertIsDisplayed()
        compose.onNodeWithText("≈ 17 phút").assertIsDisplayed()
        compose.onNodeWithText("Map Preview").assertIsDisplayed()
        compose.onNodeWithText("Bắt đầu theo dõi").assertDoesNotExist()

        list.performScrollToNode(hasText("Đi bộ 180 m"))
        compose.onNodeWithText("Đi bộ 180 m").assertIsDisplayed()
        list.performScrollToNode(hasText("Giá vé 7.000đ"))
        compose.onNodeWithText("Giá vé 7.000đ").assertIsDisplayed()
        list.performScrollToNode(hasText("Đi bộ 120 m"))
        compose.onNodeWithText("Đi bộ 120 m").assertIsDisplayed()

        compose.onNodeWithContentDescription("Quay lại").performClick()
        assertTrue(backPressed)
    }

    @Test
    fun sameStopTransferHidesZeroMeterWalk() {
        val plan = Plan(
            legs = listOf(
                Leg.Walk(pO, pA, listOf(pO, pA), 100.0, 75),
                Leg.Ride(1, "1-0", 1, 2, 1, listOf(pA, pB), fareVnd = 7000, seconds = 300, waitSeconds = 120),
                Leg.Ride(2, "2-0", 2, 4, 1, listOf(pB, pC), fareVnd = 7000, seconds = 360, waitSeconds = 180),
                Leg.Walk(pC, pD, listOf(pC, pD), 90.0, 65)
            ),
            totalSeconds = 1100,
            transferCount = 1,
            walkMeters = 190.0,
            fare = normalFare(2)
        )
        val timeline = PlanTimelineMapper.map(plan, destination, stopsById, routeNumbers)
        val overlay = PlanOverlayMapper.map(plan, origin, destination, stopsById, directionsById)

        compose.setContent {
            TravelGoTheme {
                PlanMapDetailScreen(
                    timeline = timeline,
                    overlay = overlay,
                    myLocation = null,
                    onBack = {},
                    planMapContent = { _, modifier -> Box(modifier) }
                )
            }
        }

        val list = compose.onNodeWithTag("plan-detail-list")
        list.performScrollToNode(hasText("Chuyển tuyến tại Thị Nghè Bình Thạnh"))
        compose.onNodeWithText("Chuyển tuyến tại Thị Nghè Bình Thạnh").assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText("Đi bộ 0 m", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun crossStopTransferShowsExpectedLabels() {
        val crossStopPlan = Plan(
            legs = listOf(
                Leg.Ride(1, "1-0", 1, 2, 1, listOf(pA, pB), fareVnd = 7000, seconds = 300, waitSeconds = 120),
                Leg.Walk(pB, pB2, listOf(pB, pB2), 145.0, 110),
                Leg.Ride(3, "3-0", 3, 4, 1, listOf(pB2, pC), fareVnd = 7000, seconds = 300, waitSeconds = 120)
            ),
            totalSeconds = 970,
            transferCount = 1,
            walkMeters = 145.0,
            fare = normalFare(2)
        )
        val crossTimeline = PlanTimelineMapper.map(crossStopPlan, destination, stopsById, routeNumbers)
        val crossOverlay = PlanOverlayMapper.map(crossStopPlan, origin, destination, stopsById, directionsById)

        compose.setContent {
            TravelGoTheme {
                PlanMapDetailScreen(
                    timeline = crossTimeline,
                    overlay = crossOverlay,
                    myLocation = null,
                    onBack = {},
                    planMapContent = { _, modifier -> Box(modifier) }
                )
            }
        }

        val list = compose.onNodeWithTag("plan-detail-list")
        list.performScrollToNode(hasText("Tại trạm Bến Thành — Trung tâm Quận 1"))
        compose.onNodeWithText("Tại trạm Bến Thành — Trung tâm Quận 1").assertIsDisplayed()
        list.performScrollToNode(hasText("Đi bộ 145 m sang trạm Cầu Thị Nghè Hướng Thủ Đức"))
        compose.onNodeWithText("Đi bộ 145 m sang trạm Cầu Thị Nghè Hướng Thủ Đức").assertIsDisplayed()
    }

    @Test
    fun openOnMapButtonEmitsJourneyOverlayIncludingIntermediateStops() {
        val plan = Plan(
            legs = listOf(
                Leg.Walk(pO, pA, listOf(pO, pA), 180.0, 130),
                Leg.Ride(1, "1-0", 1, 4, 2, listOf(pA, pB, pC), fareVnd = 7000, seconds = 600, waitSeconds = 180, distanceMeters = 2700.0),
                Leg.Walk(pC, pD, listOf(pC, pD), 120.0, 90)
            ),
            totalSeconds = 1000,
            transferCount = 0,
            walkMeters = 300.0,
            fare = normalFare(1)
        )
        val timeline = PlanTimelineMapper.map(plan, destination, stopsById, routeNumbers)
        val overlay = PlanOverlayMapper.map(plan, origin, destination, stopsById, directionsById)
        var openedOverlay: MapFocusOverlay? = null

        compose.setContent {
            TravelGoTheme {
                PlanMapDetailScreen(
                    timeline = timeline,
                    overlay = overlay,
                    myLocation = null,
                    onBack = {},
                    onOpenOnMap = { openedOverlay = it }
                )
            }
        }

        compose.onNodeWithTag("plan-detail-open-map").assertIsDisplayed().performClick()

        val focus = openedOverlay
        assertTrue("Expected onOpenOnMap to emit MapFocusOverlay", focus != null)
        org.junit.Assert.assertEquals("Tuyến 01", focus!!.title)
        assertTrue(focus.markers.any { it.role == MapMarkerRole.Intermediate && it.label == stopB.name })
        assertTrue(focus.markers.any { it.role == MapMarkerRole.Secondary })
        assertTrue(focus.markers.any { it.role == MapMarkerRole.Neutral })
    }
}
