package com.travelgo.app.feature.journey.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.travelgo.app.core.database.TravelGoDatabase
import com.travelgo.app.core.database.dao.WalkRouteCacheDao
import com.travelgo.app.core.database.entity.WalkRouteCacheEntity
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.feature.journey.domain.WALK_CACHE_TTL_MILLIS
import com.travelgo.app.feature.journey.domain.WalkErrorKind
import com.travelgo.app.feature.journey.domain.WalkResult
import com.travelgo.app.feature.journey.domain.WalkRouteProvider
import com.travelgo.app.feature.journey.domain.WalkSource
import com.travelgo.app.feature.journey.domain.encodePolyline6
import com.travelgo.app.feature.journey.domain.roundCoord4Key
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CachingWalkRouteProviderTest {
    private lateinit var database: TravelGoDatabase
    private lateinit var dao: WalkRouteCacheDao
    private var nowMillis = 1_700_000_000_000L

    private val origin = LatLng(10.772100, 106.698300)
    private val destination = LatLng(10.769900, 106.699100)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, TravelGoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.walkRouteCacheDao()
        nowMillis = 1_700_000_000_000L
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun offlineMissReturnsErrorWithoutInsertingFakeData() = runBlocking {
        val remote = object : WalkRouteProvider {
            override suspend fun route(from: LatLng, to: LatLng): WalkResult =
                WalkResult.Error(WalkErrorKind.Network)
        }
        val provider = CachingWalkRouteProvider(dao, remote, clock = { 10_000L })

        val result = provider.route(origin, destination)

        assertEquals(WalkResult.Error(WalkErrorKind.Network), result)
        assertTrue(dao.getAll().isEmpty())
    }

    @Test
    fun samePointShortCircuitsWithoutDatabaseOrNetwork() = runBlocking {
        val calls = AtomicInteger(0)
        val remote = object : WalkRouteProvider {
            override suspend fun route(from: LatLng, to: LatLng): WalkResult {
                calls.incrementAndGet()
                return WalkResult.Error(WalkErrorKind.Server)
            }
        }
        val provider = CachingWalkRouteProvider(dao, remote, clock = { 10_000L })

        val result = provider.route(origin, origin) as WalkResult.Ok

        assertEquals(0, calls.get())
        assertTrue(dao.getAll().isEmpty())
        assertEquals(0.0, result.distanceMeters, 1e-9)
        assertEquals(0, result.durationSeconds)
        assertTrue(result.geometry.isNotEmpty())
    }

    @Test
    fun corruptedEmptyGeometryCacheEntryIsSkipped() = runBlocking {
        dao.insert(
            WalkRouteCacheEntity(
                fromLat4 = roundCoord4Key(origin.latitude),
                fromLng4 = roundCoord4Key(origin.longitude),
                toLat4 = roundCoord4Key(destination.latitude),
                toLng4 = roundCoord4Key(destination.longitude),
                fromLat = origin.latitude,
                fromLng = origin.longitude,
                toLat = destination.latitude,
                toLng = destination.longitude,
                geometry = "",
                distanceMeters = 500.0,
                durationSeconds = 360,
                service = "valhalla",
                retrievedAt = 10_000L
            )
        )
        val remote = object : WalkRouteProvider {
            override suspend fun route(from: LatLng, to: LatLng): WalkResult = WalkResult.Ok(
                geometry = listOf(from, to),
                distanceMeters = 799.0,
                durationSeconds = 634,
                source = WalkSource.Network,
                retrievedAt = 10_500L
            )
        }
        val provider = CachingWalkRouteProvider(dao, remote, clock = { 10_500L })

        val result = provider.route(origin, destination) as WalkResult.Ok

        assertEquals(WalkSource.Network, result.source)
        assertEquals(799.0, result.distanceMeters, 1e-6)
    }

    @Test
    fun warmPersistsSuccessesCapsConcurrencyAndReportsFailures() = runBlocking {
        val active = AtomicInteger(0)
        val maxActive = AtomicInteger(0)
        val stops = (1..14).map { idx -> LatLng(origin.latitude + idx * 0.001, origin.longitude) }
        val remote = object : WalkRouteProvider {
            override suspend fun route(from: LatLng, to: LatLng): WalkResult {
                val nowActive = active.incrementAndGet()
                maxActive.accumulateAndGet(nowActive, ::maxOf)
                try {
                    delay(15)
                    val idx = kotlin.math.round((to.latitude - origin.latitude) / 0.001).toInt()
                    return if (idx == 3 || idx == 9) {
                        WalkResult.Error(WalkErrorKind.Timeout)
                    } else {
                        WalkResult.Ok(
                            geometry = listOf(from, to),
                            distanceMeters = 100.0 * idx,
                            durationSeconds = 80 * idx,
                            source = WalkSource.Network,
                            retrievedAt = 50_000L
                        )
                    }
                } finally {
                    active.decrementAndGet()
                }
            }
        }
        val provider = CachingWalkRouteProvider(dao, remote, clock = { 50_000L })

        val report = provider.warm(origin, stops, limit = 10)

        assertTrue("Concurrency exceeded 10: ${maxActive.get()}", maxActive.get() <= 10)
        assertEquals(12, report.succeeded)
        assertEquals(2, report.failed.size)
        assertTrue(report.failed.all { it.error == WalkErrorKind.Timeout })
        assertEquals(12, dao.getAll().size)
    }

    @Test
    fun cacheHitWithinEightMetersIncludingAcrossRoundingBoundary() = runBlocking {
        val cachedFrom = LatLng(10.772149, 106.698300)
        val queryFrom = LatLng(10.772152, 106.698300)
        var networkCalls = 0
        val remote = object : WalkRouteProvider {
            override suspend fun route(from: LatLng, to: LatLng): WalkResult {
                networkCalls++
                return WalkResult.Ok(
                    geometry = listOf(from, to),
                    distanceMeters = 320.0,
                    durationSeconds = 240,
                    source = WalkSource.Network,
                    retrievedAt = nowMillis
                )
            }
        }
        val provider = CachingWalkRouteProvider(dao, remote, clock = { nowMillis })

        val first = provider.route(cachedFrom, destination)
        assertTrue(first is WalkResult.Ok)
        assertEquals(WalkSource.Network, (first as WalkResult.Ok).source)
        assertEquals(1, networkCalls)

        val second = provider.route(queryFrom, destination)
        assertTrue(second is WalkResult.Ok)
        assertEquals(WalkSource.Cache, (second as WalkResult.Ok).source)
        assertEquals(1, networkCalls)
    }

    @Test
    fun shiftBeyondEightMetersMissesCacheAndRefetches() = runBlocking {
        var networkCalls = 0
        val remote = object : WalkRouteProvider {
            override suspend fun route(from: LatLng, to: LatLng): WalkResult {
                networkCalls++
                return WalkResult.Ok(
                    geometry = listOf(from, to),
                    distanceMeters = 300.0 + networkCalls,
                    durationSeconds = 220,
                    source = WalkSource.Network,
                    retrievedAt = nowMillis
                )
            }
        }
        val provider = CachingWalkRouteProvider(dao, remote, clock = { nowMillis })

        provider.route(origin, destination)
        val shiftedOrigin = LatLng(origin.latitude + 0.00010, origin.longitude)
        val second = provider.route(shiftedOrigin, destination)

        assertEquals(2, networkCalls)
        assertEquals(WalkSource.Network, (second as WalkResult.Ok).source)
    }

    @Test
    fun picksNewestValidEntryWhenMultipleMatch() = runBlocking {
        dao.insert(
            WalkRouteCacheEntity(
                fromLat4 = roundCoord4Key(origin.latitude),
                fromLng4 = roundCoord4Key(origin.longitude),
                toLat4 = roundCoord4Key(destination.latitude),
                toLng4 = roundCoord4Key(destination.longitude),
                fromLat = origin.latitude,
                fromLng = origin.longitude,
                toLat = destination.latitude,
                toLng = destination.longitude,
                geometry = encodePolyline6(listOf(origin, destination)),
                distanceMeters = 200.0,
                durationSeconds = 150,
                service = "valhalla",
                retrievedAt = nowMillis - 5_000L
            )
        )
        dao.insert(
            WalkRouteCacheEntity(
                fromLat4 = roundCoord4Key(origin.latitude),
                fromLng4 = roundCoord4Key(origin.longitude),
                toLat4 = roundCoord4Key(destination.latitude),
                toLng4 = roundCoord4Key(destination.longitude),
                fromLat = origin.latitude,
                fromLng = origin.longitude,
                toLat = destination.latitude,
                toLng = destination.longitude,
                geometry = encodePolyline6(listOf(origin, destination)),
                distanceMeters = 265.0,
                durationSeconds = 210,
                service = "valhalla",
                retrievedAt = nowMillis - 1_000L
            )
        )

        val offlineRemote = object : WalkRouteProvider {
            override suspend fun route(from: LatLng, to: LatLng): WalkResult =
                WalkResult.Error(WalkErrorKind.Network)
        }
        val provider = CachingWalkRouteProvider(dao, offlineRemote, clock = { nowMillis })
        val result = provider.route(origin, destination) as WalkResult.Ok

        assertEquals(WalkSource.Cache, result.source)
        assertEquals(265.0, result.distanceMeters, 1e-6)
        assertEquals(210, result.durationSeconds)
    }

    @Test
    fun entryOlderThanThirtyDaysIsNotReusedAndGetsCleanedUp() = runBlocking {
        var online = true
        val remote = object : WalkRouteProvider {
            override suspend fun route(from: LatLng, to: LatLng): WalkResult =
                if (online) {
                    WalkResult.Ok(
                        geometry = listOf(from, to),
                        distanceMeters = 250.0,
                        durationSeconds = 190,
                        source = WalkSource.Network,
                        retrievedAt = nowMillis
                    )
                } else {
                    WalkResult.Error(WalkErrorKind.Network)
                }
        }
        val provider = CachingWalkRouteProvider(dao, remote, clock = { nowMillis })

        val initial = provider.route(origin, destination)
        assertEquals(WalkSource.Network, (initial as WalkResult.Ok).source)
        assertEquals(1, dao.getAll().size)

        nowMillis += WALK_CACHE_TTL_MILLIS - 1_000L
        online = false
        val stillValid = provider.route(origin, destination)
        assertEquals(WalkSource.Cache, (stillValid as WalkResult.Ok).source)

        nowMillis += 2_000L
        val expired = provider.route(origin, destination)
        assertEquals(WalkResult.Error(WalkErrorKind.Network), expired)
        assertEquals(0, dao.getAll().size)
    }
}
