package com.travelgo.app.feature.routes.domain

import com.travelgo.app.acceptance.readTestBaselineResource
import com.travelgo.app.core.baseline.AssetDataRepository
import com.travelgo.app.core.designsystem.map.MapBusDirection
import com.travelgo.app.core.designsystem.map.MapLineRole
import com.travelgo.app.core.designsystem.map.MapMarkerRole
import com.travelgo.app.core.designsystem.map.MapSimulatedRouteRef
import com.travelgo.app.core.designsystem.map.toMapBusMarkers
import com.travelgo.app.core.domain.SimulatedBusPosition
import com.travelgo.app.core.model.Headway
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.OperatingHours
import com.travelgo.app.core.model.Route
import com.travelgo.app.core.model.RouteDirection
import com.travelgo.app.core.model.ShapeSegment
import com.travelgo.app.core.model.Stop
import com.travelgo.app.core.model.StopVisit
import com.travelgo.app.core.model.formatFare
import com.travelgo.app.core.model.formatHeadway
import com.travelgo.app.core.model.formatHours
import com.travelgo.app.feature.routes.ui.toMapFocusOverlay
import com.travelgo.app.feature.routes.ui.toMultiDirectionMapFocusOverlay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteDetailTest {
    @Test fun formatsMinutesAndFares() {
        assertEquals("12 - 18 phút", formatHeadway(Headway(12, 18)))
        assertEquals("60 phút", formatHeadway(Headway(60, 60)))
        assertEquals("05:05 - 21:00", formatHours(OperatingHours(305, 1260)))
        assertEquals("7.000đ", formatFare(7000))
    }

    @Test fun verifiesBaselineFaresAndCompletePaths() = runBlocking {
        val data = AssetDataRepository(::readTestBaselineResource).loadBaseline()
        val stops = data.stops.associateBy { it.id }
        assertEquals("5.000đ", formatFare(data.routes.single { it.routeNo == "01" }.fareVnd))
        assertEquals("7.000đ", formatFare(data.routes.single { it.routeNo == "D4" }.fareVnd))
        for (direction in data.directions) {
            val detail = direction.detail(stops)
            assertEquals(direction.visits.size - 1, detail.segments.size)
            detail.segments.forEachIndexed { i, line ->
                val b = direction.visits[i + 1]
                assertTrue(b.segment.path.size >= 2)
                assertEquals(b.segment.path, line.points)
            }
        }
        val single = data.directions.first().let { it.copy(visits = it.visits.take(1)) }.detail(stops)
        assertTrue(single.segments.isEmpty())
        assertEquals(single.visits.single().stop.name, single.title)
    }

    @Test fun routeDetailOverlayIncludesStartIntermediateAndEndStops() {
        val s1 = Stop(1, "Bến Thành", "Q1", LatLng(10.771, 106.698), "ben thanh")
        val s2 = Stop(2, "Hàm Nghi", "Q1", LatLng(10.772, 106.701), "ham nghi")
        val s3 = Stop(3, "Hải Triều", "Q1", LatLng(10.773, 106.704), "hai trieu")
        val s4 = Stop(4, "Chợ Lớn", "Q5", LatLng(10.751, 106.651), "cho lon")
        val route = Route(
            id = 1,
            routeNo = "01",
            name = "Bến Thành - Chợ Lớn",
            type = "Phổ thông",
            operator = "Test",
            fareVnd = 5000,
            headway = Headway(10, 15),
            operatingHours = OperatingHours(300, 1230),
            timeOfTrip = "35",
            totalTrip = "120",
            timetableIn = "",
            timetableOut = "",
            directionIds = listOf("R1:0")
        )
        val detail = DirectionDetail(
            visits = listOf(DetailVisit(s1), DetailVisit(s2), DetailVisit(s3), DetailVisit(s4)),
            segments = listOf(
                RouteSegment(listOf(s1.location, s2.location)),
                RouteSegment(listOf(s2.location, s3.location)),
                RouteSegment(listOf(s3.location, s4.location))
            )
        )

        val overlay = detail.toMapFocusOverlay(route = route)

        assertEquals("Tuyến 01 · Chiều đi", overlay.title)
        assertEquals("Bến Thành - Chợ Lớn", overlay.subtitle)
        assertEquals(3, overlay.polylines.size)
        assertTrue(overlay.polylines.all { it.role == MapLineRole.Primary && !it.dashed })
        assertEquals(
            listOf(
                MapMarkerRole.Intermediate,
                MapMarkerRole.Intermediate,
                MapMarkerRole.Secondary,
                MapMarkerRole.Neutral
            ),
            overlay.markers.map { it.role }
        )
        assertEquals(
            listOf("Hàm Nghi", "Hải Triều", "Bến Thành", "Chợ Lớn"),
            overlay.markers.map { it.label }
        )
        assertEquals(2, overlay.cameraPoints.size)

        // Tuyến chỉ có 1 trạm: chỉ có 1 marker điểm bắt đầu, không trùng lặp
        val singleOverlay = DirectionDetail(
            visits = listOf(DetailVisit(s1)),
            segments = emptyList(),
            directionIndex = 1
        ).toMapFocusOverlay(route = route)
        assertEquals("Tuyến 01 · Chiều về", singleOverlay.title)
        assertEquals(listOf(MapMarkerRole.Secondary), singleOverlay.markers.map { it.role })
        assertEquals(listOf("Bến Thành"), singleOverlay.markers.map { it.label })

        // Mở trên bản đồ chính cho tuyến 2 chiều: đủ 3 lớp Chiều đi (xanh dương), Chiều về (vàng), Cả 2
        val inbound = DirectionDetail(
            visits = listOf(DetailVisit(s4), DetailVisit(s3), DetailVisit(s1)),
            segments = listOf(
                RouteSegment(listOf(s4.location, s3.location)),
                RouteSegment(listOf(s3.location, s1.location))
            ),
            directionIndex = 1
        )
        val multi = toMultiDirectionMapFocusOverlay(
            route = route,
            directions = listOf(detail, inbound),
            selectedIndex = 0
        )
        assertEquals("Tuyến 01", multi.title)
        assertEquals(listOf("Chiều đi", "Chiều về", "Cả 2"), multi.layers.map { it.label })
        assertEquals(0, multi.activeLayerIndex)
        assertTrue(multi.layers[0].polylines.all { it.role == MapLineRole.Outbound })
        assertTrue(multi.layers[1].polylines.all { it.role == MapLineRole.Return })
        assertTrue(multi.layers[2].polylines.any { it.role == MapLineRole.Outbound })
        assertTrue(multi.layers[2].polylines.any { it.role == MapLineRole.Return })
        // Chiều đi và Chiều về có cờ đích (Neutral), còn chế độ Cả 2 không hiện cờ đích
        assertEquals(1, multi.layers[0].markers.count { it.role == MapMarkerRole.Neutral })
        assertEquals(1, multi.layers[1].markers.count { it.role == MapMarkerRole.Neutral })
        assertEquals(0, multi.layers[2].markers.count { it.role == MapMarkerRole.Neutral })
        assertEquals(2, multi.layers[2].markers.count { it.role == MapMarkerRole.Secondary })

        // Tham chiếu mô phỏng gắn chính xác cho từng lớp: Chiều đi (0), Chiều về (1), Cả 2 (null)
        assertEquals(MapSimulatedRouteRef(route.id, 0), overlay.simulatedRoute)
        assertEquals(MapSimulatedRouteRef(route.id, 0), overlay.activeSimulatedRoute)
        assertEquals(MapSimulatedRouteRef(route.id, 1), singleOverlay.simulatedRoute)
        assertEquals(MapSimulatedRouteRef(route.id, 0), multi.simulatedRoute)
        assertEquals(MapSimulatedRouteRef(route.id, 0), multi.layers[0].simulatedRoute)
        assertEquals(MapSimulatedRouteRef(route.id, 1), multi.layers[1].simulatedRoute)
        assertEquals(MapSimulatedRouteRef(route.id, null), multi.layers[2].simulatedRoute)
        assertEquals(MapSimulatedRouteRef(route.id, 0), multi.activeSimulatedRoute)
        assertEquals(MapSimulatedRouteRef(route.id, 1), multi.copy(activeLayerIndex = 1).activeSimulatedRoute)
        assertEquals(MapSimulatedRouteRef(route.id, null), multi.copy(activeLayerIndex = 2).activeSimulatedRoute)
    }

    @Test fun preservesActualDirectionIndexForSingleDirectionRouteAndMapsBusDirections() {
        val s1 = Stop(1, "Bến Thành", "Q1", LatLng(10.771, 106.698), "ben thanh")
        val s2 = Stop(2, "Chợ Lớn", "Q5", LatLng(10.751, 106.651), "cho lon")
        val stops = mapOf(s1.id to s1, s2.id to s2)
        val route = Route(
            id = 42,
            routeNo = "42",
            name = "Bến Thành - Chợ Lớn",
            type = "Phổ thông",
            operator = "Test",
            fareVnd = 5000,
            headway = Headway(10, 15),
            operatingHours = OperatingHours(300, 1230),
            timeOfTrip = "30",
            totalTrip = "80",
            timetableIn = "",
            timetableOut = "",
            directionIds = listOf("R42:1")
        )
        val returnOnlyDirection = RouteDirection(
            id = "R42:1",
            routeId = 42,
            direction = 1,
            name = "Chiều về",
            visits = listOf(
                StopVisit(s1.id, 1, ShapeSegment(emptyList(), 0.0)),
                StopVisit(s2.id, 2, ShapeSegment(listOf(s1.location, s2.location), 2000.0))
            )
        ).detail(stops)

        val singleMulti = toMultiDirectionMapFocusOverlay(
            route = route,
            directions = listOf(returnOnlyDirection),
            selectedIndex = 0
        )
        assertEquals(MapSimulatedRouteRef(42, 1), singleMulti.activeSimulatedRoute)

        val markers = listOf(
            SimulatedBusPosition("b0", 42, directionIndex = 0, busIndex = 0, position = s1.location, bearingDegrees = 90f, isDwelling = false),
            SimulatedBusPosition("b1", 42, directionIndex = 1, busIndex = 0, position = s2.location, bearingDegrees = 270f, isDwelling = true, dwellingStopId = s2.id)
        ).toMapBusMarkers()
        assertEquals(2, markers.size)
        assertEquals(MapBusDirection.Outbound, markers[0].direction)
        assertEquals(90f, markers[0].bearingDegrees, 0.01f)
        assertEquals(s1.location, markers[0].point)
        assertEquals(MapBusDirection.Return, markers[1].direction)
        assertEquals(270f, markers[1].bearingDegrees, 0.01f)
        assertEquals(s2.location, markers[1].point)

        // Multi-layer overlay with explicit null simulatedRoute on a layer must NOT fall back to root
        val explicitNullLayer = com.travelgo.app.core.designsystem.map.MapFocusOverlay(
            title = "Test",
            simulatedRoute = MapSimulatedRouteRef(42, 0),
            layers = listOf(
                com.travelgo.app.core.designsystem.map.MapFocusLayer(
                    id = "walk-only",
                    label = "Đi bộ",
                    simulatedRoute = null
                )
            ),
            activeLayerIndex = 0
        )
        assertEquals(null, explicitNullLayer.activeSimulatedRoute)

        // Single direction=1 route: title matches "Chiều về" (not hardcoded index 0)
        assertEquals("Tuyến 42 · Chiều về", singleMulti.title)
        assertEquals(MapSimulatedRouteRef(42, 1), singleMulti.simulatedRoute)
    }
}
