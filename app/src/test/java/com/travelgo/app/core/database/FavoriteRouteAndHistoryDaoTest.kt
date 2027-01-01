package com.travelgo.app.core.database

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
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
        dao.recordEntry(entry(p1, p2), maxEntries = 3)
        val afterDedupe = dao.observeRecent(3).first().map { it.toDomain() }
        assertEquals(3, afterDedupe.size)
        assertEquals("Điểm A", afterDedupe.first().originName)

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
    fun migration5To6DropsFavoritePlacesAndPreservesAllOtherTables() = runBlocking {
        val dbFile = File(tempFolder.root, "migration_5_to_6.db")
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
                """
                CREATE TABLE `walk_route_cache` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `fromLat4` INTEGER NOT NULL,
                    `fromLng4` INTEGER NOT NULL,
                    `toLat4` INTEGER NOT NULL,
                    `toLng4` INTEGER NOT NULL,
                    `fromLat` REAL NOT NULL,
                    `fromLng` REAL NOT NULL,
                    `toLat` REAL NOT NULL,
                    `toLng` REAL NOT NULL,
                    `geometry` TEXT NOT NULL,
                    `distanceMeters` REAL NOT NULL,
                    `durationSeconds` INTEGER NOT NULL,
                    `service` TEXT NOT NULL,
                    `retrievedAt` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                CREATE INDEX `index_walk_route_cache_fromLat4_fromLng4_toLat4_toLng4`
                ON `walk_route_cache` (`fromLat4`, `fromLng4`, `toLat4`, `toLng4`)
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                CREATE TABLE `geocode_cache` (
                    `cacheKey` TEXT NOT NULL,
                    `queryText` TEXT NOT NULL,
                    `payloadJson` TEXT NOT NULL,
                    `retrievedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`cacheKey`)
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                CREATE TABLE `favorite_routes` (
                    `routeId` INTEGER NOT NULL,
                    `savedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`routeId`)
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                CREATE TABLE `favorite_stops` (
                    `stationId` INTEGER NOT NULL,
                    `savedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`stationId`)
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                CREATE TABLE `search_history` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `pairKey` TEXT NOT NULL,
                    `originName` TEXT NOT NULL,
                    `originLat` REAL NOT NULL,
                    `originLng` REAL NOT NULL,
                    `destinationName` TEXT NOT NULL,
                    `destinationLat` REAL NOT NULL,
                    `destinationLng` REAL NOT NULL,
                    `searchedAtMillis` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                CREATE INDEX `index_search_history_pairKey`
                ON `search_history` (`pairKey`)
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                CREATE INDEX `index_search_history_searchedAtMillis`
                ON `search_history` (`searchedAtMillis`)
                """.trimIndent()
            )

            sqlite.execSQL(
                "INSERT INTO favorite_places(name, label, place_group, lat, lng, createdAt) VALUES ('Nhà tôi', 'Nhà', NULL, 10.772, 106.698, 10)"
            )
            sqlite.execSQL(
                "INSERT INTO favorite_places(name, label, place_group, lat, lng, createdAt) VALUES ('Công ty', 'Nơi làm', NULL, 10.785, 106.705, 20)"
            )
            sqlite.execSQL("INSERT INTO favorite_stops(stationId, savedAt) VALUES (35, 100)")
            sqlite.execSQL("INSERT INTO favorite_stops(stationId, savedAt) VALUES (10, 200)")
            sqlite.execSQL("INSERT INTO favorite_routes(routeId, savedAt) VALUES (19, 300)")
            sqlite.execSQL("INSERT INTO favorite_routes(routeId, savedAt) VALUES (1, 400)")
            sqlite.execSQL(
                "INSERT INTO search_history(pairKey, originName, originLat, originLng, destinationName, destinationLat, destinationLng, searchedAtMillis) VALUES ('k1', 'Bến Thành', 10.772, 106.698, 'Suối Tiên', 10.866, 106.803, 500)"
            )
            sqlite.execSQL(
                "INSERT INTO search_history(pairKey, originName, originLat, originLng, destinationName, destinationLat, destinationLng, searchedAtMillis) VALUES ('k2', 'Chợ Lớn', 10.751, 106.653, 'Đầm Sen', 10.768, 106.637, 600)"
            )
            sqlite.execSQL(
                "INSERT INTO walk_route_cache(fromLat4, fromLng4, toLat4, toLng4, fromLat, fromLng, toLat, toLng, geometry, distanceMeters, durationSeconds, service, retrievedAt) VALUES (107721, 1066983, 107699, 1066991, 10.7721, 106.6983, 10.7699, 106.6991, 'geom1', 250.0, 180, 'osrm', 1000)"
            )
            sqlite.execSQL(
                "INSERT INTO walk_route_cache(fromLat4, fromLng4, toLat4, toLng4, fromLat, fromLng, toLat, toLng, geometry, distanceMeters, durationSeconds, service, retrievedAt) VALUES (107800, 1067000, 107810, 1067010, 10.7800, 106.7000, 10.7810, 106.7010, 'geom2', 140.0, 110, 'valhalla', 2000)"
            )
            sqlite.execSQL(
                "INSERT INTO geocode_cache(cacheKey, queryText, payloadJson, retrievedAt) VALUES ('ben thanh|none', 'ben thanh', '[]', 1000)"
            )
            sqlite.version = 5
        }

        val migratedDb = Room.databaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            TravelGoDatabase::class.java,
            dbFile.absolutePath
        )
            .addMigrations(TravelGoDatabase.MIGRATION_5_6)
            .allowMainThreadQueries()
            .build()

        try {
            migratedDb.openHelper.writableDatabase.query(
                "SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'favorite_places'"
            ).use { cursor ->
                assertFalse("favorite_places table should be dropped", cursor.moveToFirst())
            }

            assertEquals(listOf(10, 35), migratedDb.favoriteStopDao().observeSavedStopIds().first())
            assertEquals(listOf(1, 19), migratedDb.favoriteRouteDao().observeSavedRouteIds().first())

            val history = migratedDb.searchHistoryDao().observeRecent(10).first()
            assertEquals(2, history.size)
            assertEquals(listOf("Chợ Lớn", "Bến Thành"), history.map { it.originName })
            assertEquals(listOf("Đầm Sen", "Suối Tiên"), history.map { it.destinationName })

            val walkRoutes = migratedDb.walkRouteCacheDao().getAll()
            assertEquals(2, walkRoutes.size)
            assertEquals(listOf("geom2", "geom1"), walkRoutes.map { it.geometry })
            assertEquals(140.0, walkRoutes[0].distanceMeters, 1e-6)
            assertEquals(250.0, walkRoutes[1].distanceMeters, 1e-6)
            assertEquals(listOf("valhalla", "osrm"), walkRoutes.map { it.service })

            val geocode = migratedDb.geocodeCacheDao().findByKey("ben thanh|none")
            assertNotNull(geocode)
            assertEquals("ben thanh", geocode?.queryText)
        } finally {
            migratedDb.close()
        }
    }

    @Test
    fun migration1To6CreatesAllTablesAndDropsFavoritePlaces() = runBlocking {
        val dbFile = File(tempFolder.root, "migration_1_to_6.db")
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

        val migratedDb = Room.databaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            TravelGoDatabase::class.java,
            dbFile.absolutePath
        )
            .addMigrations(
                TravelGoDatabase.MIGRATION_1_2,
                TravelGoDatabase.MIGRATION_2_3,
                TravelGoDatabase.MIGRATION_3_4,
                TravelGoDatabase.MIGRATION_4_5,
                TravelGoDatabase.MIGRATION_5_6
            )
            .allowMainThreadQueries()
            .build()

        try {
            migratedDb.openHelper.writableDatabase.query(
                "SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'favorite_places'"
            ).use { cursor ->
                assertFalse(cursor.moveToFirst())
            }
            assertTrue(migratedDb.favoriteStopDao().toggle(stationId = 35, savedAt = 100L))
            assertTrue(migratedDb.favoriteRouteDao().toggle(routeId = 19, savedAt = 100L))
            assertEquals(listOf(35), migratedDb.favoriteStopDao().observeSavedStopIds().first())
            assertEquals(listOf(19), migratedDb.favoriteRouteDao().observeSavedRouteIds().first())
        } finally {
            migratedDb.close()
        }
    }
}
