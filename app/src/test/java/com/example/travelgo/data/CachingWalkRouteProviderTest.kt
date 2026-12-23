package com.example.travelgo.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.travelgo.data.local.TravelGoDatabase
import com.example.travelgo.data.local.walk.WalkRouteCacheDao
import com.example.travelgo.data.local.walk.WalkRouteCacheEntity
import com.example.travelgo.data.walk.CachingWalkRouteProvider
import com.example.travelgo.domain.WalkErrorKind
import com.example.travelgo.domain.WalkResult
import com.example.travelgo.domain.WalkRouteProvider
import com.example.travelgo.domain.WalkSource
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.domain.roundCoord4Key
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
@Config(sdk = [34])
class CachingWalkRouteProviderTest {
    private lateinit var database: TravelGoDatabase
    private lateinit var dao: WalkRouteCacheDao
    private val origin = LatLng(10.7721, 106.6983)
    private val destination = LatLng(10.7766, 106.7032)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, TravelGoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.walkRouteCacheDao()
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
}
