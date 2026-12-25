package com.example.travelgo.ui.routesearch

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.travelgo.domain.Leg
import com.example.travelgo.domain.PlacePoint
import com.example.travelgo.domain.PlaceSource
import com.example.travelgo.domain.Plan
import com.example.travelgo.domain.PlanTimelineMapper
import com.example.travelgo.domain.model.FareStatus
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.domain.model.RouteDirection
import com.example.travelgo.domain.model.ShapeSegment
import com.example.travelgo.domain.model.Stop
import com.example.travelgo.domain.model.StopVisit
import com.example.travelgo.domain.model.SynthesizedFrom
import com.example.travelgo.domain.PlanFare
import com.example.travelgo.ui.theme.TravelGoTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(sdk = [34], fontScale = 1.0f)
class PlanDetailSheetTest : PlanDetailSheetChecks()

@Config(sdk = [34], fontScale = 1.3f)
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
                StopVisit(1, 1, ShapeSegment(emptyList(), 0.0), false, null),
                StopVisit(2, 2, ShapeSegment(listOf(pA, pB), 1200.0), false, null),
                StopVisit(4, 3, ShapeSegment(listOf(pB, pC), 1500.0), false, null)
            )
        ),
        RouteDirection(
            "2-0", 2, 0, "",
            listOf(
                StopVisit(2, 1, ShapeSegment(emptyList(), 0.0), false, null),
                StopVisit(4, 2, ShapeSegment(listOf(pB, pC), 1400.0), false, null)
            )
        ),
        RouteDirection(
            "3-0", 3, 0, "",
            listOf(
                StopVisit(3, 1, ShapeSegment(emptyList(), 0.0), false, null),
                StopVisit(4, 2, ShapeSegment(listOf(pB2, pC), 1300.0), false, null)
            )
        ),
        RouteDirection(
            "4-0", 4, 0, "",
            listOf(
                StopVisit(1, 1, ShapeSegment(emptyList(), 0.0), false, null),
                StopVisit(4, 2, ShapeSegment(emptyList(), 0.0), true, SynthesizedFrom(1, 1))
            )
        )
    ).associateBy { it.id }

    private val routeNumbers = mapOf(1 to "08", 2 to "19", 3 to "53", 4 to "57")
    private val origin = PlacePoint("Nhà tôi", pO.latitude, pO.longitude, PlaceSource.Favorite)
    private val destination = PlacePoint("Cổng Suối Tiên", pD.latitude, pD.longitude, PlaceSource.Station)

    private fun normalFare(count: Int) = PlanFare(
        totalAmountVnd = 7000 * count,
        hasConflict = false,
        hasMissing = false,
        legFares = List(count) { FareStatus.Normal(7000) }
    )

    @Test
    fun directPlanShowsTimelineAndActions() {
        val plan = Plan(
            legs = listOf(
                Leg.Walk(pO, pA, listOf(pO, pA), 180.0, 130),
                Leg.Ride(1, "1-0", 1, 4, 2, listOf(pA, pB, pC), estimated = false, fare = FareStatus.Normal(7000), seconds = 600, waitSeconds = 180),
                Leg.Walk(pC, pD, listOf(pC, pD), 120.0, 90)
            ),
            totalSeconds = 1000,
            transferCount = 0,
            walkMeters = 300.0,
            fare = normalFare(1)
        )
        val timeline = PlanTimelineMapper.map(plan, destination, stopsById, directionsById, routeNumbers)
        var showedMap = false
        var closed = false

        compose.setContent {
            TravelGoTheme {
                PlanDetailContent(
                    timeline = timeline,
                    onDismiss = { closed = true },
                    onShowOnMap = { showedMap = true }
                )
            }
        }

        val list = compose.onNodeWithTag("plan-detail-list")
        compose.onNodeWithText("Tuyến 08").assertIsDisplayed()
        compose.onNodeWithText("Giá vé · 7.000đ").assertIsDisplayed()
        list.performScrollToNode(hasText("Đi bộ 180 m · ≈ 130 giây"))
        compose.onNodeWithText("Đi bộ 180 m · ≈ 130 giây").assertIsDisplayed()
        list.performScrollToNode(hasText("2 trạm · ≈ 13 phút"))
        compose.onNodeWithText("2 trạm · ≈ 13 phút").assertIsDisplayed()
        list.performScrollToNode(hasText("Đi bộ 120 m · ≈ 90 giây"))
        compose.onNodeWithText("Đi bộ 120 m · ≈ 90 giây").assertIsDisplayed()
        val listBounds = list.fetchSemanticsNode().boundsInRoot
        val lastWalkBounds = compose.onNodeWithText("Đi bộ 120 m · ≈ 90 giây").fetchSemanticsNode().boundsInRoot
        assertTrue(lastWalkBounds.right <= listBounds.right)

        compose.onNodeWithTag("plan-detail-show-map").performClick()
        assertTrue(showedMap)
        compose.onNodeWithTag("plan-detail-close").performClick()
        assertTrue(closed)
    }

    @Test
    fun sameStopTransferHidesZeroMeterWalk() {
        val plan = Plan(
            legs = listOf(
                Leg.Walk(pO, pA, listOf(pO, pA), 100.0, 75),
                Leg.Ride(1, "1-0", 1, 2, 1, listOf(pA, pB), estimated = false, fare = FareStatus.Normal(7000), seconds = 300, waitSeconds = 120),
                Leg.Ride(2, "2-0", 2, 4, 1, listOf(pB, pC), estimated = false, fare = FareStatus.Normal(7000), seconds = 360, waitSeconds = 180),
                Leg.Walk(pC, pD, listOf(pC, pD), 90.0, 65)
            ),
            totalSeconds = 1100,
            transferCount = 1,
            walkMeters = 190.0,
            fare = normalFare(2)
        )
        val timeline = PlanTimelineMapper.map(plan, destination, stopsById, directionsById, routeNumbers)

        compose.setContent {
            TravelGoTheme {
                PlanDetailContent(timeline = timeline, onDismiss = {}, onShowOnMap = {})
            }
        }

        val list = compose.onNodeWithTag("plan-detail-list")
        list.performScrollToNode(hasText("Chuyển tuyến tại Thị Nghè Bình Thạnh"))
        compose.onNodeWithText("Chuyển tuyến tại Thị Nghè Bình Thạnh").assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText("Đi bộ 0 m", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun crossStopTransferAndMissingShapeShowExpectedLabels() {
        val crossStopPlan = Plan(
            legs = listOf(
                Leg.Ride(1, "1-0", 1, 2, 1, listOf(pA, pB), estimated = false, fare = FareStatus.Normal(7000), seconds = 300, waitSeconds = 120),
                Leg.Walk(pB, pB2, listOf(pB, pB2), 145.0, 110),
                Leg.Ride(3, "3-0", 3, 4, 1, listOf(pB2, pC), estimated = false, fare = FareStatus.Normal(7000), seconds = 300, waitSeconds = 120)
            ),
            totalSeconds = 970,
            transferCount = 1,
            walkMeters = 145.0,
            fare = normalFare(2)
        )
        val crossTimeline = PlanTimelineMapper.map(crossStopPlan, destination, stopsById, directionsById, routeNumbers)

        compose.setContent {
            TravelGoTheme {
                PlanDetailContent(timeline = crossTimeline, onDismiss = {}, onShowOnMap = {})
            }
        }

        val list = compose.onNodeWithTag("plan-detail-list")
        list.performScrollToNode(hasText("Tại trạm Bến Thành — Trung tâm Quận 1"))
        compose.onNodeWithText("Tại trạm Bến Thành — Trung tâm Quận 1").assertIsDisplayed()
        list.performScrollToNode(hasText("Đi bộ 145 m sang trạm Cầu Thị Nghè Hướng Thủ Đức · ≈ 110 giây"))
        compose.onNodeWithText("Đi bộ 145 m sang trạm Cầu Thị Nghè Hướng Thủ Đức · ≈ 110 giây").assertIsDisplayed()
        list.performScrollToNode(hasText("Tại trạm Khu Du Lịch Văn Hoá Suối Tiên Rất Dài"))
        compose.onNodeWithText("Tại trạm Khu Du Lịch Văn Hoá Suối Tiên Rất Dài").assertIsDisplayed()
    }

    @Test
    fun missingShapePlanShowsIllustrativeCaptionAndEstimatedDuration() {
        val missingPlan = Plan(
            legs = listOf(
                Leg.Walk(pO, pA, listOf(pO, pA), 100.0, 75),
                Leg.Ride(4, "4-0", 1, 4, 1, listOf(pA, pC), estimated = true, fare = FareStatus.Normal(7000), seconds = 420, waitSeconds = 180),
                Leg.Walk(pC, pD, listOf(pC, pD), 100.0, 75)
            ),
            totalSeconds = 750,
            transferCount = 0,
            walkMeters = 200.0,
            fare = normalFare(1),
            estimated = true
        )
        val timeline = PlanTimelineMapper.map(missingPlan, destination, stopsById, directionsById, routeNumbers)

        compose.setContent {
            TravelGoTheme {
                PlanDetailContent(timeline = timeline, onDismiss = {}, onShowOnMap = {})
            }
        }

        compose.onNodeWithTag("plan-detail-list").performScrollToNode(hasText("1 trạm · ≈ 10 phút (ước tính)"))
        compose.onNodeWithText("1 trạm · ≈ 10 phút (ước tính)").assertIsDisplayed()
        compose.onNodeWithText("* Bổ sung từ chiều ngược").assertIsDisplayed()
        assertTrue(
            compose.onAllNodesWithText(PlanTimelineMapper.ILLUSTRATIVE_CAPTION)
                .fetchSemanticsNodes().size >= 2
        )
    }

    @Test
    fun modalSheetWrapperDisplaysContentAndInvokesCallbacks() {
        val plan = Plan(
            legs = listOf(
                Leg.Walk(pO, pA, listOf(pO, pA), 150.0, 110),
                Leg.Ride(1, "1-0", 1, 4, 2, listOf(pA, pB, pC), estimated = false, fare = FareStatus.Normal(7000), seconds = 600, waitSeconds = 180)
            ),
            totalSeconds = 890,
            transferCount = 0,
            walkMeters = 150.0,
            fare = normalFare(1)
        )
        val timeline = PlanTimelineMapper.map(plan, destination, stopsById, directionsById, routeNumbers)
        var showedMap = false
        var dismissed = false

        compose.setContent {
            TravelGoTheme {
                PlanDetailSheet(
                    timeline = timeline,
                    onDismiss = { dismissed = true },
                    onShowOnMap = { showedMap = true }
                )
            }
        }

        compose.onNodeWithText("Chi tiết phương án").assertIsDisplayed()
        compose.onNodeWithTag("plan-detail-list").assertIsDisplayed()
        compose.onNodeWithTag("plan-detail-show-map").performClick()
        assertTrue(showedMap)
        compose.onNodeWithTag("plan-detail-close").performClick()
        assertTrue(dismissed)
    }
}
