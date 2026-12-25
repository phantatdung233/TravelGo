package com.example.travelgo.data

import com.example.travelgo.data.source.asset.AssetDataRepository
import com.example.travelgo.domain.model.FareStatus
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File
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
    private fun read(name: String) = File("src/main/assets/baseline", name).readBytes()

    @Test
    fun loadsRealAssetsOnceForConcurrentCallers() = runBlocking {
        val reads = AtomicInteger()
        val repository = AssetDataRepository { name -> reads.incrementAndGet(); read(name) }
        val results = List(8) { async { repository.loadBaseline() } }.awaitAll()
        val data = results.first()
        assertTrue(results.all { it === data })
        assertEquals(4, reads.get())
        assertEquals(129, data.routes.size)
        assertEquals(256, data.directions.size)
        assertEquals(4343, data.stops.size)
        assertEquals(124, data.routes.count { it.group == com.example.travelgo.domain.model.RouteGroup.REGULAR })
        assertEquals(5, data.routes.count { it.group == com.example.travelgo.domain.model.RouteGroup.SPECIAL })
        for ((id, fare) in mapOf(24 to 15000, 82 to 23000, 134 to 15000)) {
            assertEquals(FareStatus.Normal(fare), data.routes.single { it.id == id }.fare)
        }
        val expectedSources = mapOf(
            "R8:0" to Triple(535, 1, 56),
            "R57:0" to Triple(43, 1, 13),
            "R130:1" to Triple(3678, 0, 13)
        )
        for ((directionId, expected) in expectedSources) {
            val visit = data.directions.single { it.id == directionId }.visits.single { it.synthesized }
            assertEquals(expected.first, visit.stopId)
            assertEquals(expected.second, visit.synthesizedFrom!!.direction)
            assertEquals(expected.third, visit.synthesizedFrom.stationOrder)
        }
        assertEquals(10462, data.directions.sumOf { it.visits.size })
        assertEquals(1, data.stops.count { it.id == 35 })
        assertEquals(3, data.directions.sumOf { row -> row.visits.count { it.synthesized } })
        assertEquals(330000, (data.routes.single { it.id == 336 }.fare as FareStatus.FareConflict).amountVnd)
        assertEquals(FareStatus.FareMissing, data.routes.single { it.routeNo == "DL02" }.fare)
        for (routeNo in listOf("DL01", "DL02")) {
            assertEquals(1, data.routes.single { it.routeNo == routeNo }.directionIds.size)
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
        assertEquals(129, repository.loadBaseline().routes.size)
    }
}
