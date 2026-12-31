package com.travelgo.app.core.database

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.travelgo.app.core.database.entity.GeocodeCacheEntity
import com.travelgo.app.core.database.entity.SearchHistoryEntity
import com.travelgo.app.core.database.entity.toDomain
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.PlaceSource
import com.travelgo.app.core.model.buildSearchHistoryPairKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class FavoriteRouteAndHistoryDaoTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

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
    fun favoriteRouteDaoToggleAndObserve() = runBlocking {
        val dao = db.favoriteRouteDao()

        assertTrue(dao.observeSavedRouteIds().first().isEmpty())
        assertTrue(dao.toggle(routeId = 19, savedAt = 100L))
        assertTrue(dao.isSaved(19))
        assertEquals(listOf(19), dao.observeSavedRouteIds().first())

        assertTrue(dao.toggle(routeId = 1, savedAt = 101L))
        assertEquals(listOf(1, 19), dao.observeSavedRouteIds().first())

        assertFalse(dao.toggle(routeId = 19, savedAt = 102L))
        assertFalse(dao.isSaved(19))
        assertEquals(listOf(1), dao.observeSavedRouteIds().first())
    }

    @Test
    fun favoriteStopDaoToggleAndObserve() = runBlocking {
        val dao = db.favoriteStopDao()

        assertTrue(dao.observeSavedStopIds().first().isEmpty())
        assertTrue(dao.toggle(stationId = 35, savedAt = 100L))
        assertTrue(dao.isSaved(35))
        assertEquals(listOf(35), dao.observeSavedStopIds().first())

        assertTrue(dao.toggle(stationId = 10, savedAt = 101L))
        assertEquals(listOf(10, 35), dao.observeSavedStopIds().first())

        assertFalse(dao.toggle(stationId = 35, savedAt = 102L))
        assertFalse(dao.isSaved(35))
        assertEquals(listOf(10), dao.observeSavedStopIds().first())
    }

    @Test
    fun searchHistoryDaoDeduplicatesTrimsToMaxAndClears() = runBlocking {
        val dao = db.searchHistoryDao()
        var now = 1000L

        fun entry(origin: PlacePoint, dest: PlacePoint): SearchHistoryEntity {
            now += 10L
            return SearchHistoryEntity(
                pairKey = buildSearchHistoryPairKey(origin, dest),
                originName = origin.name,
                originLat = origin.lat,
                originLng = origin.lng,
                destinationName = dest.name,
                destinationLat = dest.lat,
                destinationLng = dest.lng,
                searchedAtMillis = now
            )
        }

        val p1 = PlacePoint("Điểm A", 10.77, 106.70, PlaceSource.Address)
        val p2 = PlacePoint("Điểm B", 10.78, 106.71, PlaceSource.Address)
        val p3 = PlacePoint("Điểm C", 10.79, 106.72, PlaceSource.Address)
        val p4 = PlacePoint("Điểm D", 10.80, 106.73, PlaceSource.Address)

        dao.recordEntry(entry(p1, p2), maxEntries = 3)
        dao.recordEntry(entry(p2, p3), maxEntries = 3)
        dao.recordEntry(entry(p3, p4), maxEntries = 3)
        // Re-recording (p1, p2) moves it to most recent without duplicating
        dao.recordEntry(entry(p1, p2), maxEntries = 3)
        val afterDedupe = dao.observeRecent(3).first().map { it.toDomain() }
        assertEquals(3, afterDedupe.size)
        assertEquals("Điểm A", afterDedupe.first().originName)

        // Adding a 4th distinct pair trims the oldest
        dao.recordEntry(entry(p4, p1), maxEntries = 3)
        val afterTrim = dao.observeRecent(3).first().map { it.toDomain() }
        assertEquals(3, afterTrim.size)
        assertEquals(listOf("Điểm D", "Điểm A", "Điểm C"), afterTrim.map { it.originName })

        dao.deleteById(afterTrim.first().id)
        assertEquals(2, dao.observeRecent(3).first().size)

        dao.clearAll()
        assertTrue(dao.observeRecent(3).first().isEmpty())
    }

    @Test
    fun geocodeCacheDaoUpsertFindAndDeleteExpired() = runBlocking {
        val dao = db.geocodeCacheDao()
        dao.upsert(GeocodeCacheEntity("k1", "q1", "[]", 1_000L))
        dao.upsert(GeocodeCacheEntity("k2", "q2", "[]", 5_000L))

        assertNotNull(dao.findByKey("k1"))
        dao.deleteExpired(minRetrievedAt = 3_000L)
        assertNull(dao.findByKey("k1"))
        assertEquals(listOf("k2"), dao.getAll().map { it.cacheKey })
    }

    @Test
    fun migration1To5CreatesAllTablesAndPreservesFavoritePlaces() {
        val dbFile = File(tempFolder.root, "migration_test.db")
        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { sqlite ->
            sqlite.execSQL(
                """
                CREATE TABLE `favorite_places` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `name` TEXT NOT NULL,
                    `label` TEXT,
                    `place_group` TEXT,
                    `lat` REAL NOT NULL,
                    `lng` REAL NOT NULL,
                    `createdAt` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                "INSERT INTO favorite_places(name, label, place_group, lat, lng, createdAt) VALUES ('Công ty', 'Nơi làm việc', NULL, 10.77, 106.70, 1)"
            )
            sqlite.version = 1
        }

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(
                ApplicationProvider.getApplicationContext()
            )
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(5) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(
                        db: SupportSQLiteDatabase,
                        oldVersion: Int,
                        newVersion: Int
                    ) {
                        TravelGoDatabase.MIGRATION_1_2.migrate(db)
                        TravelGoDatabase.MIGRATION_2_3.migrate(db)
                        TravelGoDatabase.MIGRATION_3_4.migrate(db)
                        TravelGoDatabase.MIGRATION_4_5.migrate(db)
                    }
                })
                .build()
        )

        val migrated = helper.writableDatabase
        migrated.query("SELECT name FROM favorite_places").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Công ty", cursor.getString(0))
        }
        migrated.execSQL(
            "INSERT INTO walk_route_cache(fromLat4, fromLng4, toLat4, toLng4, fromLat, fromLng, toLat, toLng, geometry, distanceMeters, durationSeconds, service, retrievedAt) VALUES (107721, 1066983, 107699, 1066991, 10.7721, 106.6983, 10.7699, 106.6991, 'abc', 250.0, 180, 'valhalla', 1000)"
        )
        migrated.execSQL(
            "INSERT INTO geocode_cache(cacheKey, queryText, payloadJson, retrievedAt) VALUES ('ben thanh|none', 'ben thanh', '[]', 1000)"
        )
        migrated.execSQL("INSERT INTO favorite_routes(routeId, savedAt) VALUES (19, 100)")
        migrated.query("SELECT routeId FROM favorite_routes").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(19, cursor.getInt(0))
        }
        migrated.execSQL("INSERT INTO favorite_stops(stationId, savedAt) VALUES (35, 100)")
        migrated.query("SELECT stationId FROM favorite_stops").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(35, cursor.getInt(0))
        }
        migrated.execSQL(
            "INSERT INTO search_history(pairKey, originName, originLat, originLng, destinationName, destinationLat, destinationLng, searchedAtMillis) VALUES ('k', 'A', 10.7, 106.7, 'B', 10.8, 106.8, 200)"
        )
        migrated.query("SELECT originName FROM search_history").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("A", cursor.getString(0))
        }
        helper.close()
    }
}
