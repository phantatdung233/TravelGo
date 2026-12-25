package com.example.travelgo.domain

import com.example.travelgo.domain.model.LatLng
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class WalkRouteDomainTest {

    @Test
    fun roundCoord4RoundsToFourDecimals() {
        assertEquals(107721L, roundCoord4Key(10.77214))
        assertEquals(107722L, roundCoord4Key(10.77216))
        assertEquals(10.7721, roundCoord4(10.77214), 1e-9)
        assertEquals(106.6983, roundCoord4(106.69832), 1e-9)
    }

    @Test
    fun sameWalkPointTriggersBelowOneMeter() {
        val origin = LatLng(10.7721, 106.6983)
        // ~0.55 m north
        val veryClose = LatLng(10.772105, 106.6983)
        // ~2.2 m north
        val farther = LatLng(10.77212, 106.6983)

        assertTrue(isSameWalkPoint(origin, origin))
        assertTrue(isSameWalkPoint(origin, veryClose))
        assertFalse(isSameWalkPoint(origin, farther))
    }

    @Test
    fun toleranceAcceptsWithinEightMetersAndRejectsOutside() {
        val a = LatLng(10.772100, 106.698300)
        val b = LatLng(10.776600, 106.703200)
        // ~6.6 m shift
        val aWithin = LatLng(10.772160, 106.698300)
        // ~11.1 m shift
        val aOutside = LatLng(10.772200, 106.698300)

        assertTrue(isWithinWalkCacheTolerance(aWithin, b, a, b))
        assertFalse(isWithinWalkCacheTolerance(aOutside, b, a, b))
        assertFalse(isWithinWalkCacheTolerance(a, aOutside, a, b))
    }

    @Test
    fun cacheExpiryMatchesThirtyDayBoundary() {
        val now = 10_000_000_000L
        assertFalse(isWalkCacheExpired(retrievedAt = now - WALK_CACHE_TTL_MILLIS, nowMillis = now))
        assertTrue(isWalkCacheExpired(retrievedAt = now - WALK_CACHE_TTL_MILLIS - 1L, nowMillis = now))
    }

    @Test
    fun polyline6RoundTripAndInvalidInputs() {
        val points = listOf(
            LatLng(10.772127, 106.698069),
            LatLng(10.771500, 106.698500),
            LatLng(10.770099, 106.698920)
        )
        val encoded = encodePolyline6(points)
        val decoded = decodePolyline6(encoded)

        assertEquals(points.size, decoded.size)
        points.zip(decoded).forEach { (expected, actual) ->
            assertEquals(expected.latitude, actual.latitude, 1e-6)
            assertEquals(expected.longitude, actual.longitude, 1e-6)
        }
        assertTrue(decodePolyline6("").isEmpty())
        assertTrue(decodePolyline6("abc").isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun okResultRejectsEmptyGeometry() {
        WalkResult.Ok(
            geometry = emptyList(),
            distanceMeters = 100.0,
            durationSeconds = 80,
            source = WalkSource.Network,
            retrievedAt = 1L
        )
    }

    @Test
    fun warmCapsConcurrencyAtTenAndCollectsFailuresWithoutThrowing() = runBlocking {
        val active = AtomicInteger(0)
        val maxActive = AtomicInteger(0)
        val origin = LatLng(10.7721, 106.6983)
        val stops = (1..25).map { idx -> LatLng(10.7721 + idx * 0.001, 106.6983) }

        val fake = object : WalkRouteProvider {
            override suspend fun route(from: LatLng, to: LatLng): WalkResult {
                val current = active.incrementAndGet()
                maxActive.accumulateAndGet(current, ::maxOf)
                try {
                    delay(20)
                    val stopIndex = kotlin.math.round((to.latitude - origin.latitude) / 0.001).toInt()
                    return when {
                        stopIndex % 7 == 0 -> throw RuntimeException("unexpected crash")
                        stopIndex % 5 == 0 -> WalkResult.Error(WalkErrorKind.Server)
                        else -> WalkResult.Ok(
                            geometry = listOf(from, to),
                            distanceMeters = 250.0,
                            durationSeconds = 180,
                            source = WalkSource.Network,
                            retrievedAt = 1000L
                        )
                    }
                } finally {
                    active.decrementAndGet()
                }
            }
        }

        val report = fake.warm(origin, stops, limit = 20)

        assertTrue("Expected concurrency <= 10, was ${maxActive.get()}", maxActive.get() <= 10)
        assertTrue("Expected concurrency > 1, was ${maxActive.get()}", maxActive.get() > 1)
        assertEquals(stops.size, report.succeeded + report.failed.size)
        assertTrue(report.failed.any { it.error == WalkErrorKind.Server })
        assertTrue(report.failed.any { it.error == WalkErrorKind.Network })
    }
}
