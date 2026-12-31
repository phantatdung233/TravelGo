package com.travelgo.app.feature.history.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.travelgo.app.core.database.TravelGoDatabase
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.PlaceSource
import kotlinx.coroutines.flow.first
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
class RoomSearchHistoryRepositoryTest {

    private lateinit var db: TravelGoDatabase

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, TravelGoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun searchHistoryDeduplicatesTrimsToMaxAndClears() = runBlocking {
        var now = 1000L
        val repo = RoomSearchHistoryRepository(db.searchHistoryDao(), maxEntries = 3) { now += 10L; now }

        val p1 = PlacePoint("Điểm A", 10.77, 106.70, PlaceSource.Address)
        val p2 = PlacePoint("Điểm B", 10.78, 106.71, PlaceSource.Address)
        val p3 = PlacePoint("Điểm C", 10.79, 106.72, PlaceSource.Address)
        val p4 = PlacePoint("Điểm D", 10.80, 106.73, PlaceSource.Address)

        repo.record(p1, p2)
        repo.record(p2, p3)
        repo.record(p3, p4)
        repo.record(p1, p2)
        val afterDedupe = repo.observeRecent().first()
        assertEquals(3, afterDedupe.size)
        assertEquals("Điểm A", afterDedupe.first().originName)

        repo.record(p4, p1)
        val afterTrim = repo.observeRecent().first()
        assertEquals(3, afterTrim.size)
        assertEquals(listOf("Điểm D", "Điểm A", "Điểm C"), afterTrim.map { it.originName })

        repo.delete(afterTrim.first().id)
        assertEquals(2, repo.observeRecent().first().size)

        repo.clearAll()
        assertTrue(repo.observeRecent().first().isEmpty())
    }
}
