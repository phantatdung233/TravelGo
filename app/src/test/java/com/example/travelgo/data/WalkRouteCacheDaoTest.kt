package com.example.travelgo.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.travelgo.data.local.TravelGoDatabase
import com.example.travelgo.data.local.walk.WalkRouteCacheDao
import com.example.travelgo.data.local.walk.WalkRouteCacheEntity
import com.example.travelgo.data.walk.CachingWalkRouteProvider
import com.example.travelgo.domain.WALK_CACHE_TTL_MILLIS
import com.example.travelgo.domain.WalkErrorKind
import com.example.travelgo.domain.WalkResult
import com.example.travelgo.domain.WalkRouteProvider
import com.example.travelgo.domain.WalkSource
import com.example.travelgo.domain.encodePolyline6
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.domain.roundCoord4Key
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WalkRouteCacheDaoTest {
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
    fun cacheHitWithinEightMetersIncludingAcrossRoundingBoundary() = runBlocking {
        // Lưu sát ranh làm tròn 10.772149 (làm tròn -> 10.7721)
        val cachedFrom = LatLng(10.772149, 106.698300)
        // Điểm truy vấn 10.772152 (làm tròn -> 10.7722), lệch ~0.33 m (<= 8 m)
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
        // Dịch ~11.1 m về phía bắc (> 8 m)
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

        // Tua đồng hồ 29 ngày, tắt mạng -> vẫn trúng cache
        nowMillis += WALK_CACHE_TTL_MILLIS - 1_000L
        online = false
        val stillValid = provider.route(origin, destination)
        assertEquals(WalkSource.Cache, (stillValid as WalkResult.Ok).source)

        // Tua quá 30 ngày -> không trả dữ liệu quá hạn khi mất mạng và dọn bản ghi hết hạn
        nowMillis += 2_000L
        val expired = provider.route(origin, destination)
        assertEquals(WalkResult.Error(WalkErrorKind.Network), expired)
        assertEquals(0, dao.getAll().size)
    }
}
