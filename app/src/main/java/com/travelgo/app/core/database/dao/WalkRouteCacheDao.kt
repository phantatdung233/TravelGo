package com.travelgo.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.travelgo.app.core.database.entity.WalkRouteCacheEntity

@Dao
interface WalkRouteCacheDao {
    @Query(
        """
        SELECT * FROM walk_route_cache
        WHERE fromLat4 BETWEEN :fromLatMin AND :fromLatMax
          AND fromLng4 BETWEEN :fromLngMin AND :fromLngMax
          AND toLat4 BETWEEN :toLatMin AND :toLatMax
          AND toLng4 BETWEEN :toLngMin AND :toLngMax
          AND retrievedAt >= :minRetrievedAt
        ORDER BY retrievedAt DESC, id DESC
        """
    )
    suspend fun findCandidates(
        fromLatMin: Long,
        fromLatMax: Long,
        fromLngMin: Long,
        fromLngMax: Long,
        toLatMin: Long,
        toLatMax: Long,
        toLngMin: Long,
        toLngMax: Long,
        minRetrievedAt: Long
    ): List<WalkRouteCacheEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: WalkRouteCacheEntity): Long

    @Query("DELETE FROM walk_route_cache WHERE retrievedAt < :minRetrievedAt")
    suspend fun deleteExpired(minRetrievedAt: Long): Int

    @Query("SELECT * FROM walk_route_cache ORDER BY retrievedAt DESC, id DESC")
    suspend fun getAll(): List<WalkRouteCacheEntity>

    @Query("DELETE FROM walk_route_cache")
    suspend fun clearAll(): Int
}
