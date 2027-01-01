package com.travelgo.app.core.domain

import com.travelgo.app.acceptance.readTestBaselineResource
import com.travelgo.app.core.baseline.AssetDataRepository
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.Stop
import com.travelgo.app.core.model.haversineMeters
import com.travelgo.app.core.model.normalizeQuery
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbyStopsTest {
    private val center = LatLng(0.0, 0.0)
    private fun stop(id: Int, meters: Int) =
        Stop(id, "Trùng tên", "", LatLng(Math.toDegrees(meters / 6371000.0), 0.0), "")

    @Test
    fun distancesAndBoundary() {
        assertEquals(0.0, haversineMeters(center, center), 0.001)
        assertEquals(111.195, haversineMeters(center, LatLng(0.001, 0.0)), 0.01)
        assertEquals(55.597, haversineMeters(LatLng(60.0, 0.0), LatLng(60.0, 0.001)), 0.01)
        val stops = listOf(stop(4, 501), stop(3, 500), stop(2, 500), stop(1, 499), stop(1, 499))
        assertEquals(listOf(1, 2, 3), nearbyStops(stops, center, 500).map { it.stop.id })
    }

    @Test
    fun baselineSearchAndVisits() = runBlocking {
        val data = AssetDataRepository(::readTestBaselineResource).loadBaseline()
        val index = StationIndex(data)
        assertEquals(42, data.directions.sumOf { d -> d.visits.count { it.stopId == 35 } })
        assertEquals(1, index.search("ben xe buyt sai gon").orEmpty().count { it.id == 35 })
        assertNull(index.search("l"))
        assertNotNull(index.search("lê"))
        assertTrue(index.search("  LÊ   LỢI ").orEmpty().any { normalizeQuery(it.address).contains("le loi") })
        val services = index.services(35)
        assertEquals(index.routeCount(35), services.size)
        val directions = services.single { it.route.id == 3 }.directions
        assertTrue(directions.any { it.endsWith(" · 56/56") })
        assertTrue(directions.any { it.endsWith(" · 1/53") })
        val blank = (1..9).map { stop(it, 0) }
        val noAddresses = StationIndex(data.copy(stops = blank, directions = emptyList()))
        assertEquals(blank, noAddresses.search("trung"))
        assertEquals(emptyList<Stop>(), noAddresses.search("le loi"))
    }
}
