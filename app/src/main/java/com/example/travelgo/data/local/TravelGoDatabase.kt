package com.example.travelgo.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.travelgo.data.local.favorites.FavoritePlaceDao
import com.example.travelgo.data.local.favorites.FavoritePlaceEntity

@Database(
    entities = [FavoritePlaceEntity::class],
    version = 1,
    exportSchema = false
)
abstract class TravelGoDatabase : RoomDatabase() {
    abstract fun favoritePlaceDao(): FavoritePlaceDao

    companion object {
        private const val DATABASE_NAME = "travelgo.db"

        @Volatile
        private var instance: TravelGoDatabase? = null

        fun getInstance(context: Context): TravelGoDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    TravelGoDatabase::class.java,
                    DATABASE_NAME
                ).build().also { instance = it }
            }
    }
}
