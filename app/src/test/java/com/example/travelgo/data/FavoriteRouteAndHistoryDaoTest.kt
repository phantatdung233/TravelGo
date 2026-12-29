package com.example.travelgo.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.travelgo.data.local.TravelGoDatabase
import com.example.travelgo.data.local.favorites.RoomFavoriteRoutesRepository
import com.example.travelgo.data.local.history.RoomSearchHistoryRepository
import com.example.travelgo.data.preferences.PreferencesThemeRepository
import com.example.travelgo.domain.PlacePoint
import com.example.travelgo.domain.PlaceSource
import com.example.travelgo.domain.ThemeMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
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
    fun favoriteRoutesToggleAndObserve() = runTest {
        var now = 100L
        val repo = RoomFavoriteRoutesRepository(db.favoriteRouteDao()) { now++ }

        assertTrue(repo.observeSavedRouteIds().first().isEmpty())
        assertTrue(repo.toggle(19))
        assertTrue(repo.isSaved(19))
        assertEquals(setOf(19), repo.observeSavedRouteIds().first())

        assertTrue(repo.toggle(1))
        assertEquals(setOf(1, 19), repo.observeSavedRouteIds().first())

        assertFalse(repo.toggle(19))
        assertFalse(repo.isSaved(19))
        assertEquals(setOf(1), repo.observeSavedRouteIds().first())
    }

    @Test
    fun searchHistoryDeduplicatesTrimsToMaxAndClears() = runTest {
        var now = 1000L
        val repo = RoomSearchHistoryRepository(db.searchHistoryDao(), maxEntries = 3) { now += 10L; now }

        val p1 = PlacePoint("Điểm A", 10.77, 106.70, PlaceSource.Address)
        val p2 = PlacePoint("Điểm B", 10.78, 106.71, PlaceSource.Address)
        val p3 = PlacePoint("Điểm C", 10.79, 106.72, PlaceSource.Address)
        val p4 = PlacePoint("Điểm D", 10.80, 106.73, PlaceSource.Address)

        repo.record(p1, p2)
        repo.record(p2, p3)
        repo.record(p3, p4)
        // Re-recording (p1, p2) moves it to most recent without duplicating
        repo.record(p1, p2)
        val afterDedupe = repo.observeRecent().first()
        assertEquals(3, afterDedupe.size)
        assertEquals("Điểm A", afterDedupe.first().originName)

        // Adding a 4th distinct pair trims the oldest
        repo.record(p4, p1)
        val afterTrim = repo.observeRecent().first()
        assertEquals(3, afterTrim.size)
        assertEquals(listOf("Điểm D", "Điểm A", "Điểm C"), afterTrim.map { it.originName })

        repo.delete(afterTrim.first().id)
        assertEquals(2, repo.observeRecent().first().size)

        repo.clearAll()
        assertTrue(repo.observeRecent().first().isEmpty())
    }

    @Test
    fun migration3To4CreatesNewTablesAndPreservesFavoritePlaces() {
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
            sqlite.version = 3
        }

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(
                ApplicationProvider.getApplicationContext()
            )
                .name(dbFile.absolutePath)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(4) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(
                        db: androidx.sqlite.db.SupportSQLiteDatabase,
                        oldVersion: Int,
                        newVersion: Int
                    ) {
                        TravelGoDatabase.MIGRATION_3_4.migrate(db)
                    }
                })
                .build()
        )

        val migrated = helper.writableDatabase
        migrated.query("SELECT name FROM favorite_places").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Công ty", cursor.getString(0))
        }
        migrated.execSQL("INSERT INTO favorite_routes(routeId, savedAt) VALUES (19, 100)")
        migrated.query("SELECT routeId FROM favorite_routes").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(19, cursor.getInt(0))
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

    @Test
    fun themePreferenceRepositoryDefaultsToSystemAndPersistsSelection() = runTest {
        val file = File(tempFolder.root, "theme.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { file }
        )
        val repo = PreferencesThemeRepository(dataStore)

        assertEquals(ThemeMode.SYSTEM, repo.observeThemeMode().first())
        repo.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, repo.observeThemeMode().first())
        repo.setThemeMode(ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, repo.observeThemeMode().first())
    }
}
