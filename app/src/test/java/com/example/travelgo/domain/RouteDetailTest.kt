package com.example.travelgo.domain

import com.example.travelgo.data.source.asset.AssetDataRepository
import com.example.travelgo.domain.model.*
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class RouteDetailTest {
    @Test fun formatsMinutesAndRawValues() {
        assertEquals("12 - 18 phút", formatHeadway(Headway.Minutes(12, 18)))
        assertEquals("60 phút", formatHeadway(Headway.Minutes(60, 60)))
        assertEquals("05:05 - 21:00", formatHours(OperatingHours.Minutes(305, 1260)))
        assertEquals("Theo lịch", formatHours(OperatingHours.RawText("Theo lịch")))
    }

    @Test fun verifiesBaselineFaresAndPaths() = runBlocking {
        val data = AssetDataRepository { File("src/main/assets/baseline", it).readBytes() }.loadBaseline()
        val stops = data.stops.associateBy { it.id }
        assertEquals("7.000đ", formatFare(data.routes.single { it.id == 8 }.fare))
        assertEquals("330000 VND", formatFare(data.routes.single { it.id == 336 }.fare))
        assertEquals("Chưa có dữ liệu giá vé", formatFare(data.routes.single { it.routeNo == "DL02" }.fare))
        assertEquals("Chưa có dữ liệu giãn cách", formatHeadway(data.routes.single { it.routeNo == "62-4" }.headway))
        for (direction in data.directions) {
            val detail = direction.detail(stops)
            assertEquals(direction.visits.size - 1, detail.segments.size)
            detail.segments.forEachIndexed { i, line ->
                val a = direction.visits[i]
                val b = direction.visits[i + 1]
                if (a.synthesized || b.synthesized || b.segment.path.isEmpty()) {
                    assertTrue(line.illustrative)
                    assertEquals(listOf(stops.getValue(a.stopId).location, stops.getValue(b.stopId).location), line.points)
                } else {
                    assertFalse(line.illustrative)
                    assertEquals(b.segment.path, line.points)
                }
            }
        }
        val single = data.directions.first().let { it.copy(visits = it.visits.take(1)) }.detail(stops)
        assertTrue(single.segments.isEmpty())
        assertEquals(single.visits.single().stop.name, single.title)
    }
}
