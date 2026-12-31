package com.travelgo.app.feature.journey.domain

import com.travelgo.app.core.model.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WalkRouteDomainTest {

    @Test
    fun roundCoord4KeyRoundsToFourDecimals() {
        assertEquals(107721L, roundCoord4Key(10.77214))
        assertEquals(107722L, roundCoord4Key(10.77216))
    }

    @Test
    fun sameWalkPointTriggersBelowOneMeter() {
        val origin = LatLng(10.7721, 106.6983)
        val veryClose = LatLng(10.772105, 106.6983)
        val farther = LatLng(10.77212, 106.6983)

        assertTrue(isSameWalkPoint(origin, origin))
        assertTrue(isSameWalkPoint(origin, veryClose))
        assertFalse(isSameWalkPoint(origin, farther))
    }

    @Test
    fun toleranceAcceptsWithinEightMetersAndRejectsOutside() {
        val a = LatLng(10.772100, 106.698300)
        val b = LatLng(10.776600, 106.703200)
        val aWithin = LatLng(10.772160, 106.698300)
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
}
