package com.travelgo.app.feature.routes.domain

import com.travelgo.app.acceptance.readTestBaselineResource
import com.travelgo.app.core.baseline.AssetDataRepository
import com.travelgo.app.core.model.Headway
import com.travelgo.app.core.model.OperatingHours
import com.travelgo.app.core.model.formatFare
import com.travelgo.app.core.model.formatHeadway
import com.travelgo.app.core.model.formatHours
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
}
