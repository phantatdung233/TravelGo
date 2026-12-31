package com.travelgo.app.feature.journey.domain

import com.travelgo.app.core.designsystem.map.MapLineRole
import com.travelgo.app.core.designsystem.map.MapMarkerRole
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.PlaceSource
import com.travelgo.app.core.model.RouteDirection
import com.travelgo.app.core.model.ShapeSegment
import com.travelgo.app.core.model.Stop
import com.travelgo.app.core.model.StopVisit
import com.travelgo.app.feature.journey.ui.toMapFocusOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanMappersTest {

    private val pOrigin = LatLng(10.770, 106.696)
    private val pA = LatLng(10.772, 106.698)
    private val pMid1 = LatLng(10.775, 106.701)
    private val pB = LatLng(10.780, 106.706)
    private val pB2 = LatLng(10.781, 106.707)
    private val pC = LatLng(10.790, 106.716)
    private val pDest = LatLng(10.792, 106.718)

    private val stopA = Stop(1, "Bến Thành", "Q1", pA, "ben thanh")
    private val stopB = Stop(2, "Thị Nghè", "Bình Thạnh", pB, "thi nghe")
    private val stopB2 = Stop(3, "Cầu Thị Nghè", "Bình Thạnh", pB2, "cau thi nghe")
    private val stopC = Stop(4, "Suối Tiên", "Thủ Đức", pC, "suoi tien")
    private val stopsById = listOf(stopA, stopB, stopB2, stopC).associateBy { it.id }

    private val dirSolid = RouteDirection(
        id = "1-0",
        routeId = 1,
        direction = 0,
        name = "unused",
        visits = listOf(
            StopVisit(1, 1, ShapeSegment(emptyList(), 0.0)),
            StopVisit(2, 2, ShapeSegment(listOf(pA, pMid1, pB), 1200.0)),
            StopVisit(4, 3, ShapeSegment(listOf(pB, pC), 1500.0))
        )
    )

    private val dirTransferSecond = RouteDirection(
        id = "2-0",
        routeId = 2,
        direction = 0,
        name = "unused",
        visits = listOf(
            StopVisit(2, 1, ShapeSegment(emptyList(), 0.0)),
            StopVisit(4, 2, ShapeSegment(listOf(pB, pC), 1400.0))
        )
    )

    private val dirCrossTransferSecond = RouteDirection(
        id = "3-0",
        routeId = 3,
        direction = 0,
        name = "unused",
        visits = listOf(
            StopVisit(3, 1, ShapeSegment(emptyList(), 0.0)),
            StopVisit(4, 2, ShapeSegment(listOf(pB2, pC), 1300.0))
        )
    )

    private val directionsById = listOf(
        dirSolid,
        dirTransferSecond,
        dirCrossTransferSecond
    ).associateBy { it.id }

    private val routeNumbers = mapOf(1 to "01", 2 to "19", 3 to "53")
    private val originPoint = PlacePoint("Điểm đi A", pOrigin.latitude, pOrigin.longitude, PlaceSource.Favorite)
    private val destPoint = PlacePoint("Điểm đến Z", pDest.latitude, pDest.longitude, PlaceSource.Station)

    @Test
    fun mapDirectPlanBuildsSolidOverlayAndTimeline() {
        val plan = Plan(
            legs = listOf(
                Leg.Walk(pOrigin, pA, listOf(pOrigin, pA), 180.0, 130),
                Leg.Ride(1, "1-0", 1, 4, 2, listOf(pA, pMid1, pB, pC), fareVnd = 7000, seconds = 600, waitSeconds = 180),
                Leg.Walk(pC, pDest, listOf(pC, pDest), 120.0, 90)
            ),
            totalSeconds = 1000,
            transferCount = 0,
            walkMeters = 300.0,
            fare = summarizeFares(listOf(7000))
        )

        val overlay = PlanOverlayMapper.map(plan, originPoint, destPoint, stopsById, directionsById)
        assertEquals(
            listOf(OverlayLineKind.WALK, OverlayLineKind.BUS_SOLID, OverlayLineKind.WALK),
            overlay.polylines.map { it.kind }
        )
        assertEquals(
            listOf(pA, pMid1, pB, pC),
            overlay.polylines[1].points
        )
        assertEquals(
            listOf(
                OverlayMarkerKind.INTERMEDIATE,
                OverlayMarkerKind.ORIGIN,
                OverlayMarkerKind.BOARD,
                OverlayMarkerKind.ALIGHT,
                OverlayMarkerKind.DESTINATION
            ),
            overlay.markers.map { it.kind }
        )
        assertEquals("Thị Nghè", overlay.markers.first().label)
        assertNotNull(overlay.cameraBounds)
        assertEquals(pOrigin.latitude, overlay.cameraBounds!!.south, 1e-6)
        assertEquals(pDest.latitude, overlay.cameraBounds!!.north, 1e-6)

        val timeline = PlanTimelineMapper.map(plan, destPoint, stopsById, directionsById, routeNumbers)
        assertEquals("Tuyến 01", timeline.routeSummary)
        assertEquals("7.000đ", timeline.fareLabel)
        assertEquals(3, timeline.steps.size)
        assertEquals("Đi bộ 180 m · ≈ 130 giây", (timeline.steps[0] as TimelineStep.Walk).headline)
        val rideStep = timeline.steps[1] as TimelineStep.Ride
        assertEquals("01", rideStep.routeNo)
        assertEquals("Bến Thành → Suối Tiên", rideStep.directionTitle)
        assertEquals("Bến Thành", rideStep.boardStopName)
        assertEquals("Suối Tiên", rideStep.alightStopName)
        assertEquals(2, rideStep.stopCount)
        assertEquals("≈ 13 phút", rideStep.durationLabel)
        assertEquals("Đi bộ 120 m · ≈ 90 giây", (timeline.steps[2] as TimelineStep.Walk).headline)
    }

    @Test
    fun mapSameStopTransferUsesSingleTransferMarkerAndNoZeroMeterWalk() {
        val plan = Plan(
            legs = listOf(
                Leg.Walk(pOrigin, pA, listOf(pOrigin, pA), 100.0, 75),
                Leg.Ride(1, "1-0", 1, 2, 1, listOf(pA, pMid1, pB), fareVnd = 7000, seconds = 300, waitSeconds = 120),
                Leg.Ride(2, "2-0", 2, 4, 1, listOf(pB, pC), fareVnd = 7000, seconds = 360, waitSeconds = 180),
                Leg.Walk(pC, pDest, listOf(pC, pDest), 90.0, 65)
            ),
            totalSeconds = 1100,
            transferCount = 1,
            walkMeters = 190.0,
            fare = summarizeFares(listOf(7000, 7000))
        )

        val overlay = PlanOverlayMapper.map(plan, originPoint, destPoint, stopsById, directionsById)
        assertEquals(1, overlay.markers.count { it.kind == OverlayMarkerKind.TRANSFER })
        assertEquals(pB, overlay.markers.single { it.kind == OverlayMarkerKind.TRANSFER }.point)
        assertEquals(2, overlay.polylines.count { it.kind == OverlayLineKind.WALK })

        val timeline = PlanTimelineMapper.map(plan, destPoint, stopsById, directionsById, routeNumbers)
        val transferStep = timeline.steps.filterIsInstance<TimelineStep.TransferSameStop>().single()
        assertEquals("Chuyển tuyến tại Thị Nghè", transferStep.headline)
        assertTrue(timeline.steps.none { it is TimelineStep.TransferWalk })
        assertTrue(timeline.steps.none { (it as? TimelineStep.Walk)?.meters == 0 })
    }

    @Test
    fun mapCrossStopTransferWalkEmitsWalkPolylineAndTransferWalkStep() {
        val plan = Plan(
            legs = listOf(
                Leg.Walk(pOrigin, pA, listOf(pOrigin, pA), 100.0, 75),
                Leg.Ride(1, "1-0", 1, 2, 1, listOf(pA, pMid1, pB), fareVnd = 7000, seconds = 300, waitSeconds = 120),
                Leg.Walk(pB, pB2, listOf(pB, pB2), 145.0, 110),
                Leg.Ride(3, "3-0", 3, 4, 1, listOf(pB2, pC), fareVnd = 7000, seconds = 300, waitSeconds = 120),
                Leg.Walk(pC, pDest, listOf(pC, pDest), 80.0, 60)
            ),
            totalSeconds = 1205,
            transferCount = 1,
            walkMeters = 325.0,
            fare = summarizeFares(listOf(7000, 7000))
        )

        val overlay = PlanOverlayMapper.map(plan, originPoint, destPoint, stopsById, directionsById)
        assertEquals(3, overlay.polylines.count { it.kind == OverlayLineKind.WALK })
        assertEquals(2, overlay.markers.count { it.kind == OverlayMarkerKind.TRANSFER })

        val timeline = PlanTimelineMapper.map(plan, destPoint, stopsById, directionsById, routeNumbers)
        val transferStep = timeline.steps.filterIsInstance<TimelineStep.TransferWalk>().single()
        assertEquals("Đi bộ 145 m sang trạm Cầu Thị Nghè · ≈ 110 giây", transferStep.headline)
    }

    @Test
    fun mapSubMeterAndOmittedWalksSkipDegeneratePolylinesAndEmitAtStop() {
        val subMeterPlan = Plan(
            legs = listOf(
                Leg.Walk(pA, pA, listOf(pA), 0.4, 0),
                Leg.Ride(1, "1-0", 1, 4, 2, listOf(pA, pMid1, pB, pC), fareVnd = 7000, seconds = 600, waitSeconds = 180)
            ),
            totalSeconds = 780,
            transferCount = 0,
            walkMeters = 0.4,
            fare = summarizeFares(listOf(7000))
        )

        val overlay = PlanOverlayMapper.map(subMeterPlan, originPoint, destPoint, stopsById, directionsById)
        assertTrue(overlay.polylines.none { it.kind == OverlayLineKind.WALK })

        val timeline = PlanTimelineMapper.map(subMeterPlan, destPoint, stopsById, directionsById, routeNumbers)
        assertEquals("Tại trạm Bến Thành", (timeline.steps.first() as TimelineStep.AtStop).headline)
        assertEquals("Tại trạm Suối Tiên", (timeline.steps.last() as TimelineStep.AtStop).headline)
    }

    @Test
    fun mapEndpointsOnlyHandlesEmptyAndPartialEndpoints() {
        val empty = PlanOverlayMapper.mapEndpointsOnly(null, null)
        assertTrue(empty.isEmpty)
        assertNull(empty.cameraBounds)

        val both = PlanOverlayMapper.mapEndpointsOnly(originPoint, destPoint)
        assertEquals(listOf(OverlayMarkerKind.ORIGIN, OverlayMarkerKind.DESTINATION), both.markers.map { it.kind })
        assertTrue(both.polylines.isEmpty())
        assertNotNull(both.cameraBounds)
        assertEquals(2, both.cameraPoints.size)
    }

    @Test
    fun crossStopTransferWithoutWalkStillEmitsTransferWalkAndFallbackKeepsSolidLine() {
        val crossNoWalkPlan = Plan(
            legs = listOf(
                Leg.Ride(1, "1-0", 1, 2, 1, listOf(pA, pB), fareVnd = 7000, seconds = 300, waitSeconds = 120),
                Leg.Ride(3, "3-0", 3, 4, 1, listOf(pB2, pC), fareVnd = 7000, seconds = 300, waitSeconds = 120)
            ),
            totalSeconds = 840,
            transferCount = 1,
            walkMeters = 0.0,
            fare = summarizeFares(listOf(7000, 7000))
        )
        val timeline = PlanTimelineMapper.map(crossNoWalkPlan, destPoint, stopsById, directionsById, routeNumbers)
        val transfer = timeline.steps.filterIsInstance<TimelineStep.TransferWalk>().single()
        assertEquals("Đi bộ 0 m sang trạm Cầu Thị Nghè · ≈ 0 giây", transfer.headline)
        assertTrue(timeline.steps.none { it is TimelineStep.TransferSameStop })

        val unknownDirPlan = Plan(
            legs = listOf(
                Leg.Ride(99, "missing-dir", 1, 4, 1, listOf(pA, pC), fareVnd = 7000, seconds = 300, waitSeconds = 180)
            ),
            totalSeconds = 480,
            transferCount = 0,
            walkMeters = 0.0,
            fare = summarizeFares(listOf(7000))
        )
        val overlay = PlanOverlayMapper.map(unknownDirPlan, originPoint, destPoint, stopsById, emptyMap())
        assertEquals(listOf(OverlayLineKind.BUS_SOLID), overlay.polylines.map { it.kind })
    }

    @Test
    fun toMapFocusOverlayMapsIntermediateStopsWalksAndHeaderLabels() {
        val stopMid = Stop(5, "Hàng Xanh", "Bình Thạnh", LatLng(10.801, 106.711), "hang xanh")
        val extendedStops = stopsById + (5 to stopMid)
        val dirWithTwoIntermediates = RouteDirection(
            id = "1-long",
            routeId = 1,
            direction = 0,
            name = "unused",
            visits = listOf(
                StopVisit(1, 1, ShapeSegment(emptyList(), 0.0)),
                StopVisit(2, 2, ShapeSegment(listOf(pA, pB), 800.0)),
                StopVisit(5, 3, ShapeSegment(listOf(pB, stopMid.location), 900.0)),
                StopVisit(4, 4, ShapeSegment(listOf(stopMid.location, pC), 1200.0))
            )
        )
        val plan = Plan(
            legs = listOf(
                Leg.Walk(pOrigin, pA, listOf(pOrigin, pA), 180.0, 130),
                Leg.Ride(1, "1-long", 1, 4, 3, listOf(pA, pB, stopMid.location, pC), fareVnd = 7000, seconds = 600, waitSeconds = 180),
                Leg.Walk(pC, pDest, listOf(pC, pDest), 120.0, 90)
            ),
            totalSeconds = 1000,
            transferCount = 0,
            walkMeters = 300.0,
            fare = summarizeFares(listOf(7000))
        )
        val dirs = directionsById + ("1-long" to dirWithTwoIntermediates)
        val overlay = PlanOverlayMapper.map(plan, originPoint, destPoint, extendedStops, dirs)
        val timeline = PlanTimelineMapper.map(plan, destPoint, extendedStops, dirs, routeNumbers)

        val focus = overlay.toMapFocusOverlay(timeline)
        assertEquals("Tuyến 01", focus.title)
        assertEquals("≈ 17 phút · 7.000đ", focus.subtitle)
        assertEquals(
            listOf(MapLineRole.Walking, MapLineRole.Primary, MapLineRole.Walking),
            focus.polylines.map { it.role }
        )
        assertEquals(
            listOf(
                MapMarkerRole.Intermediate,
                MapMarkerRole.Intermediate,
                MapMarkerRole.Secondary,
                MapMarkerRole.Primary,
                MapMarkerRole.Error,
                MapMarkerRole.Neutral
            ),
            focus.markers.map { it.role }
        )
        assertEquals(
            listOf("Thị Nghè", "Hàng Xanh"),
            focus.markers.filter { it.role == MapMarkerRole.Intermediate }.map { it.label }
        )
        assertNull("Journey plan overlay must not attach simulated route buses", focus.simulatedRoute)
        assertNull("Journey plan overlay activeSimulatedRoute must stay null", focus.activeSimulatedRoute)
    }
}
