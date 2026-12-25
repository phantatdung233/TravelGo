package com.example.travelgo.data.local.geocode

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface GeocodeCacheDao {
    @Query("SELECT * FROM geocode_cache WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun findByKey(cacheKey: String): GeocodeCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: GeocodeCacheEntity)

    @Query("DELETE FROM geocode_cache WHERE retrievedAt < :minRetrievedAt")
    suspend fun deleteExpired(minRetrievedAt: Long)

    @Query("SELECT * FROM geocode_cache")
    suspend fun getAll(): List<GeocodeCacheEntity>
}
