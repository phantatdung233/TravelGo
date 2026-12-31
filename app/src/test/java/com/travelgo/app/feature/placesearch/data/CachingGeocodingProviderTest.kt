package com.travelgo.app.feature.placesearch.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.travelgo.app.core.database.TravelGoDatabase
import com.travelgo.app.core.database.dao.GeocodeCacheDao
import com.travelgo.app.core.database.entity.GeocodeCacheEntity
import com.travelgo.app.core.domain.GeocodingProvider
import com.travelgo.app.core.model.GEOCODE_CACHE_TTL_MILLIS
import com.travelgo.app.core.model.GeocodeErrorKind
import com.travelgo.app.core.model.GeocodePlace
import com.travelgo.app.core.model.GeocodeResult
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.buildGeocodeCacheKey
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CachingGeocodingProviderTest {
    private lateinit var database: TravelGoDatabase
    private lateinit var dao: GeocodeCacheDao
    private val near = LatLng(10.7725, 106.6980)
    private val samplePlace = GeocodePlace(
        shortName = "Chợ Bến Thành",
        fullAddress = "Chợ Bến Thành, Quận 1, TP.HCM",
        secondaryAddress = "Quận 1, TP.HCM",
        location = near,
        type = "market",
        outOfServiceArea = false
    )

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, TravelGoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.geocodeCacheDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun cacheHitWithinSevenDaysSkipsRemoteAndExpiredEntryRefreshes() = runBlocking {
        var now = 10_000_000L
        val calls = AtomicInteger(0)
        val remote = object : GeocodingProvider {
            override suspend fun search(query: String, near: LatLng?): GeocodeResult {
                calls.incrementAndGet()
                return GeocodeResult.Ok(listOf(samplePlace), fromCache = false)
            }
        }
        val provider = CachingGeocodingProvider(dao, remote, clock = { now })

        val first = provider.search("Chợ Bến Thành", near) as GeocodeResult.Ok
        assertEquals(1, calls.get())
        assertFalse(first.fromCache)

        now += GEOCODE_CACHE_TTL_MILLIS - 1_000L
        val cached = provider.search("cho ben thanh", LatLng(10.7721, 106.6984)) as GeocodeResult.Ok
        assertEquals(1, calls.get())
        assertTrue(cached.fromCache)
        assertEquals(listOf(samplePlace), cached.items)

        now += 2_000L
        val refreshed = provider.search("Chợ Bến Thành", near) as GeocodeResult.Ok
        assertEquals(2, calls.get())
        assertFalse(refreshed.fromCache)
    }

    @Test
    fun emptyAndErrorResultsAreNeverCached() = runBlocking {
        var nextResult: GeocodeResult = GeocodeResult.Empty
        val remote = object : GeocodingProvider {
            override suspend fun search(query: String, near: LatLng?): GeocodeResult = nextResult
        }
        val provider = CachingGeocodingProvider(dao, remote, clock = { 10_000L })

        assertEquals(GeocodeResult.Empty, provider.search("xyz", near))
        assertTrue(dao.getAll().isEmpty())

        nextResult = GeocodeResult.Error(GeocodeErrorKind.Network)
        assertEquals(GeocodeResult.Error(GeocodeErrorKind.Network), provider.search("xyz", near))
        assertTrue(dao.getAll().isEmpty())
    }

    @Test
    fun corruptedCacheEntryFallsBackToRemote() = runBlocking {
        dao.upsert(
            GeocodeCacheEntity(
                cacheKey = buildGeocodeCacheKey("Chợ Bến Thành", near),
                queryText = "Chợ Bến Thành",
                payloadJson = "{broken",
                retrievedAt = 10_000L
            )
        )
        val remote = object : GeocodingProvider {
            override suspend fun search(query: String, near: LatLng?): GeocodeResult =
                GeocodeResult.Ok(listOf(samplePlace), fromCache = false)
        }
        val provider = CachingGeocodingProvider(dao, remote, clock = { 10_500L })

        val result = provider.search("Chợ Bến Thành", near) as GeocodeResult.Ok
        assertFalse(result.fromCache)
        assertEquals(listOf(samplePlace), result.items)
    }

    @Test
    fun cachedOutOfServiceAreaEntriesAreFilteredOut() = runBlocking {
        val mixedPayload = """
            [
              {
                "shortName": "Chợ Bến Thành",
                "fullAddress": "Chợ Bến Thành, Quận 1, TP.HCM",
                "secondaryAddress": "Quận 1, TP.HCM",
                "lat": 10.7725,
                "lng": 106.6980,
                "type": "market",
                "outOfServiceArea": false
              },
              {
                "shortName": "Hồ Gươm",
                "fullAddress": "Hồ Gươm, Hà Nội",
                "secondaryAddress": "Hà Nội",
                "lat": 21.0285,
                "lng": 105.8542,
                "type": "lake",
                "outOfServiceArea": true
              }
            ]
        """.trimIndent()
        dao.upsert(
            GeocodeCacheEntity(
                cacheKey = buildGeocodeCacheKey("Chợ Bến Thành", near),
                queryText = "Chợ Bến Thành",
                payloadJson = mixedPayload,
                retrievedAt = 10_000L
            )
        )
        val remote = object : GeocodingProvider {
            override suspend fun search(query: String, near: LatLng?): GeocodeResult =
                error("Should serve filtered in-area items from cache")
        }
        val provider = CachingGeocodingProvider(dao, remote, clock = { 10_500L })

        val result = provider.search("Chợ Bến Thành", near) as GeocodeResult.Ok
        assertTrue(result.fromCache)
        assertEquals(listOf("Chợ Bến Thành"), result.items.map { it.shortName })
    }
}
