package com.travelgo.app.core.model

import com.travelgo.app.core.domain.GeocodeRateLimiter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeocodingDomainTest {

    @Test
    fun splitDisplayNameExtractsShortNameAndSecondaryAddress() {
        val (shortName, secondary) = splitDisplayName(
            "Chợ Bến Thành, Đường Lê Lợi, Phường Bến Thành, Quận 1, TP.HCM"
        )
        assertEquals("Chợ Bến Thành", shortName)
        assertEquals("Đường Lê Lợi, Phường Bến Thành, Quận 1, TP.HCM", secondary)

        val (single, emptySecondary) = splitDisplayName("  Hồ Con Rùa  ")
        assertEquals("Hồ Con Rùa", single)
        assertEquals("", emptySecondary)
    }

    @Test
    fun isWithinHcmcServiceAreaChecks25KmRadiusAndInvalidCoordinates() {
        assertTrue(isWithinHcmcServiceArea(LatLng(10.7725, 106.6980))) // Chợ Bến Thành
        assertFalse(isWithinHcmcServiceArea(LatLng(21.0285, 105.8542))) // Hà Nội
        assertFalse(isWithinHcmcServiceArea(LatLng(Double.NaN, 106.7)))
        assertFalse(isWithinHcmcServiceArea(LatLng(95.0, 106.7)))
    }

    @Test
    fun buildGeocodeCacheKeyNormalizesQueryAndRoundsNearTo1Km() {
        val key1 = buildGeocodeCacheKey("  Đại học   Bách Khoa ", LatLng(10.7724, 106.6579))
        val key2 = buildGeocodeCacheKey("dai hoc bach khoa", LatLng(10.7711, 106.6584))
        val keyFar = buildGeocodeCacheKey("dai hoc bach khoa", LatLng(10.80, 106.66))
        val keyNoNear = buildGeocodeCacheKey("Đại học Bách Khoa", null)

        assertEquals(key1, key2)
        assertTrue(key1 != keyFar)
        assertTrue(keyNoNear.endsWith("|none"))
    }

    @Test
    fun isGeocodeCacheExpiredEnforcesSevenDayTtl() {
        val base = 1_000_000L
        assertFalse(isGeocodeCacheExpired(base, base))
        assertFalse(isGeocodeCacheExpired(base, base + GEOCODE_CACHE_TTL_MILLIS))
        assertTrue(isGeocodeCacheExpired(base, base + GEOCODE_CACHE_TTL_MILLIS + 1L))
        assertTrue(isGeocodeCacheExpired(base, base - 1L))
    }

    @Test
    fun geocodePlaceConvertsToAddressPlacePoint() {
        val place = GeocodePlace(
            shortName = "Chợ Bến Thành",
            fullAddress = "Chợ Bến Thành, Quận 1, TP.HCM",
            secondaryAddress = "Quận 1, TP.HCM",
            location = LatLng(10.7725, 106.6980),
            type = "market",
            outOfServiceArea = false
        )
        val point = place.toPlacePoint()
        assertEquals("Chợ Bến Thành", point.name)
        assertEquals(10.7725, point.lat, 1e-6)
        assertEquals(106.6980, point.lng, 1e-6)
        assertEquals(PlaceSource.Address, point.source)
    }

    @Test
    fun rateLimiterSleepsOnlyRemainingTimeToMaintainOneSecondInterval() = runBlocking {
        var now = 10_000L
        val sleeps = mutableListOf<Long>()
        val limiter = GeocodeRateLimiter(
            minIntervalMillis = 1_000L,
            clockMillis = { now },
            sleeper = { ms ->
                sleeps += ms
                now += ms
            }
        )

        limiter.acquire()
        assertTrue(sleeps.isEmpty())

        now += 350L
        limiter.acquire()
        assertEquals(listOf(650L), sleeps)

        now += 1_200L
        limiter.acquire()
        assertEquals(listOf(650L), sleeps)
    }
}
