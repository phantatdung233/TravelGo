package com.travelgo.app.core.baseline

import com.travelgo.app.acceptance.readTestBaselineResource
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class AssetDataRepositoryTest {
    @Test
    fun malformedManifestIsRejected() = runBlocking {
        val repository = AssetDataRepository { "{invalid".toByteArray() }
        try {
            repository.loadBaseline()
            fail("Expected malformed JSON to be rejected")
        } catch (_: kotlinx.serialization.SerializationException) {
            // JSON syntax errors must propagate to the ViewModel error state.
        }
    }

    private fun read(name: String) = readTestBaselineResource(name)

    @Test
    fun loadsRealAssetsOnceForConcurrentCallers() = runBlocking {
        val reads = AtomicInteger()
        val repository = AssetDataRepository { name -> reads.incrementAndGet(); read(name) }
        val results = List(8) { async { repository.loadBaseline() } }.awaitAll()
        val data = results.first()
        assertTrue(results.all { it === data })
        assertEquals(4, reads.get())
        assertEquals(118, data.routes.size)
        assertEquals(236, data.directions.size)
        assertEquals(4279, data.stops.size)
        assertEquals(9888, data.directions.sumOf { it.visits.size })
        assertEquals(1, data.stops.count { it.id == 35 })

        for ((id, fare) in mapOf(1 to 5000, 24 to 15000, 134 to 15000, 340 to 7000)) {
            assertEquals(fare, data.routes.single { it.id == id }.fareVnd)
        }

        val droppedRoutes = setOf("DL01", "DL02", "Water Bus 01", "Tuyến Phà 01", "70-3", "08", "36", "90", "62-4", "62-5", "60-3")
        assertTrue(data.routes.none { it.routeNo in droppedRoutes })
        assertTrue(data.routes.all { it.directionIds.size == 2 && it.fareVnd > 0 })
        assertTrue(data.routes.all { it.headway.minimum > 0 && it.headway.maximum >= it.headway.minimum })
        assertTrue(data.routes.all { it.operatingHours.endMinutes > it.operatingHours.startMinutes })
        assertTrue(data.directions.all { dir ->
            dir.visits.size >= 2 &&
                dir.visits.drop(1).all { it.segment.path.size >= 2 }
        })
        val referencedStopIds = data.directions.flatMapTo(mutableSetOf()) { dir -> dir.visits.map { it.stopId } }
        assertEquals(data.stops.map { it.id }.toSet(), referencedStopIds)
    }

    @Test
    fun rejectsIncompleteRoutePayloadStrictly() = runBlocking {
        val manifest = """{"version":"1.0.0","releasedAt":"2026-12-30","sizeBytes":1,"files":{},"counts":{"routes":1,"directions":1,"stops":2,"stopVisits":2}}"""
        val stops = """[{"id":1,"name":"A","address":"Q1","lat":10.77,"lng":106.7,"searchKey":"a"},{"id":2,"name":"B","address":"Q1","lat":10.78,"lng":106.7,"searchKey":"b"}]"""
        val directions = """[{"id":"R1:0","routeId":1,"direction":0,"name":"A-B","stopIds":[1,2],"stationOrders":[0,1],"segments":[{"pathPoints":[]},{"pathPoints":[[10.77,106.7],[10.78,106.7]]}]}]"""
        val routes = """[{"id":1,"routeNo":"01","name":"A - B","type":"Phổ thông - Có trợ giá","operator":"Test","fareVnd":6000,"headwayMinutes":[10,15],"operatingHours":{"startMinutes":300,"endMinutes":1200},"timeOfTrip":"30","totalTrip":"50","timetableIn":"","timetableOut":"","directionIds":["R1:0"]}]"""
        val files = mapOf(
            "manifest.json" to manifest.toByteArray(),
            "stops.json" to stops.toByteArray(),
            "directions.json" to directions.toByteArray(),
            "routes.json" to routes.toByteArray()
        )
        val repository = AssetDataRepository { name -> files.getValue(name) }
        try {
            repository.loadBaseline()
            fail("Expected single-direction route to be rejected")
        } catch (_: IllegalArgumentException) {
            // Strict completeness invariant enforced.
        }
    }

    @Test
    fun failedLoadCanBeRetried() = runBlocking {
        var broken = true
        val repository = AssetDataRepository { name ->
            if (broken) error("Missing asset")
            read(name)
        }
        try {
            repository.loadBaseline()
            fail("Expected load failure")
        } catch (_: IllegalStateException) {
            // A failed result must not enter the cache.
        }
        broken = false
        assertEquals(118, repository.loadBaseline().routes.size)
    }
}
