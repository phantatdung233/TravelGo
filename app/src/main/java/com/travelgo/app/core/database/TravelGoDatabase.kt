package com.travelgo.app.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.travelgo.app.core.database.dao.FavoritePlaceDao
import com.travelgo.app.core.database.dao.FavoriteRouteDao
import com.travelgo.app.core.database.dao.FavoriteStopDao
import com.travelgo.app.core.database.dao.GeocodeCacheDao
import com.travelgo.app.core.database.dao.SearchHistoryDao
import com.travelgo.app.core.database.dao.WalkRouteCacheDao
import com.travelgo.app.core.database.entity.FavoritePlaceEntity
import com.travelgo.app.core.database.entity.FavoriteRouteEntity
import com.travelgo.app.core.database.entity.FavoriteStopEntity
import com.travelgo.app.core.database.entity.GeocodeCacheEntity
import com.travelgo.app.core.database.entity.SearchHistoryEntity
import com.travelgo.app.core.database.entity.WalkRouteCacheEntity

@Database(
    entities = [
        FavoritePlaceEntity::class,
        WalkRouteCacheEntity::class,
        GeocodeCacheEntity::class,
        FavoriteRouteEntity::class,
        FavoriteStopEntity::class,
        SearchHistoryEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class TravelGoDatabase : RoomDatabase() {
    abstract fun favoritePlaceDao(): FavoritePlaceDao
    abstract fun walkRouteCacheDao(): WalkRouteCacheDao
    abstract fun geocodeCacheDao(): GeocodeCacheDao
    abstract fun favoriteRouteDao(): FavoriteRouteDao
    abstract fun favoriteStopDao(): FavoriteStopDao
    abstract fun searchHistoryDao(): SearchHistoryDao

    companion object {
        const val DATABASE_NAME = "travelgo.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `walk_route_cache` (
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
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_walk_route_cache_fromLat4_fromLng4_toLat4_toLng4`
                    ON `walk_route_cache` (`fromLat4`, `fromLng4`, `toLat4`, `toLng4`)
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `geocode_cache` (
                        `cacheKey` TEXT NOT NULL,
                        `queryText` TEXT NOT NULL,
                        `payloadJson` TEXT NOT NULL,
                        `retrievedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`cacheKey`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `favorite_routes` (
                        `routeId` INTEGER NOT NULL,
                        `savedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`routeId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `search_history` (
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
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_search_history_pairKey`
                    ON `search_history` (`pairKey`)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_search_history_searchedAtMillis`
                    ON `search_history` (`searchedAtMillis`)
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `favorite_stops` (
                        `stationId` INTEGER NOT NULL,
                        `savedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`stationId`)
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var instance: TravelGoDatabase? = null

        fun create(context: Context): TravelGoDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                TravelGoDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                .build()

        fun getInstance(context: Context): TravelGoDatabase =
            instance ?: synchronized(this) {
                instance ?: create(context).also { instance = it }
            }
    }
}
