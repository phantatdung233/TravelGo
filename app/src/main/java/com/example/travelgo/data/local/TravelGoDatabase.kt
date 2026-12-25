package com.example.travelgo.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.travelgo.data.local.favorites.FavoritePlaceDao
import com.example.travelgo.data.local.favorites.FavoritePlaceEntity
import com.example.travelgo.data.local.walk.WalkRouteCacheDao
import com.example.travelgo.data.local.walk.WalkRouteCacheEntity

@Database(
    entities = [
        FavoritePlaceEntity::class,
        WalkRouteCacheEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class TravelGoDatabase : RoomDatabase() {
    abstract fun favoritePlaceDao(): FavoritePlaceDao
    abstract fun walkRouteCacheDao(): WalkRouteCacheDao

    companion object {
        private const val DATABASE_NAME = "travelgo.db"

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

        @Volatile
        private var instance: TravelGoDatabase? = null

        fun getInstance(context: Context): TravelGoDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    TravelGoDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
    }
}
