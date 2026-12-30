package com.travelgo.app.core.database

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.travelgo.app.core.database.dao.WalkRouteCacheDao
import com.travelgo.app.core.database.entity.WalkRouteCacheEntity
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
@Config(sdk = [34], application = Application::class)
class WalkRouteCacheDaoTest {
    private lateinit var database: TravelGoDatabase
    private lateinit var dao: WalkRouteCacheDao
    private val nowMillis = 1_700_000_000_000L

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

    private fun entity(
        fromLat4: Long = 107_721L,
        fromLng4: Long = 1_066_983L,
        toLat4: Long = 107_699L,
        toLng4: Long = 1_066_991L,
        distanceMeters: Double = 250.0,
        durationSeconds: Int = 180,
        retrievedAt: Long = nowMillis
    ) = WalkRouteCacheEntity(
        fromLat4 = fromLat4,
        fromLng4 = fromLng4,
        toLat4 = toLat4,
        toLng4 = toLng4,
        fromLat = fromLat4 / 10_000.0,
        fromLng = fromLng4 / 10_000.0,
        toLat = toLat4 / 10_000.0,
        toLng = toLng4 / 10_000.0,
        geometry = "encoded_polyline",
        distanceMeters = distanceMeters,
        durationSeconds = durationSeconds,
        service = "valhalla",
        retrievedAt = retrievedAt
    )

    @Test
    fun findCandidatesMatchesBoundingRangeAndOrdersNewestFirst() = runBlocking {
        dao.insert(entity(fromLat4 = 107_721L, distanceMeters = 200.0, retrievedAt = nowMillis - 5_000L))
        dao.insert(entity(fromLat4 = 107_722L, distanceMeters = 265.0, retrievedAt = nowMillis - 1_000L))
        dao.insert(entity(fromLat4 = 107_730L, distanceMeters = 500.0, retrievedAt = nowMillis))

        val candidates = dao.findCandidates(
            fromLatMin = 107_720L,
            fromLatMax = 107_722L,
            fromLngMin = 1_066_982L,
            fromLngMax = 1_066_984L,
            toLatMin = 107_698L,
            toLatMax = 107_700L,
            toLngMin = 1_066_990L,
            toLngMax = 1_066_992L,
            minRetrievedAt = nowMillis - 10_000L
        )

        assertEquals(2, candidates.size)
        assertEquals(265.0, candidates[0].distanceMeters, 1e-6)
        assertEquals(200.0, candidates[1].distanceMeters, 1e-6)
    }

    @Test
    fun findCandidatesExcludesStaleEntriesAndDeleteExpiredCleansThemUp() = runBlocking {
        dao.insert(entity(distanceMeters = 180.0, retrievedAt = nowMillis - 100_000L))
        dao.insert(entity(distanceMeters = 240.0, retrievedAt = nowMillis - 1_000L))

        val fresh = dao.findCandidates(
            fromLatMin = 107_720L,
            fromLatMax = 107_722L,
            fromLngMin = 1_066_982L,
            fromLngMax = 1_066_984L,
            toLatMin = 107_698L,
            toLatMax = 107_700L,
            toLngMin = 1_066_990L,
            toLngMax = 1_066_992L,
            minRetrievedAt = nowMillis - 10_000L
        )
        assertEquals(1, fresh.size)
        assertEquals(240.0, fresh.first().distanceMeters, 1e-6)

        val deleted = dao.deleteExpired(minRetrievedAt = nowMillis - 10_000L)
        assertEquals(1, deleted)
        assertEquals(1, dao.getAll().size)

        dao.clearAll()
        assertTrue(dao.getAll().isEmpty())
    }
}
