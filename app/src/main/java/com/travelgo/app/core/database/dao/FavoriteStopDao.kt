package com.travelgo.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.travelgo.app.core.database.entity.FavoriteStopEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteStopDao {
    @Query("SELECT stationId FROM favorite_stops ORDER BY savedAt DESC, stationId ASC")
    fun observeSavedStopIds(): Flow<List<Int>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorite_stops WHERE stationId = :stationId)")
    suspend fun isSaved(stationId: Int): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: FavoriteStopEntity)

    @Query("DELETE FROM favorite_stops WHERE stationId = :stationId")
    suspend fun deleteByStationId(stationId: Int)

    @Transaction
    suspend fun toggle(stationId: Int, savedAt: Long): Boolean {
        return if (isSaved(stationId)) {
            deleteByStationId(stationId)
            false
        } else {
            insert(FavoriteStopEntity(stationId = stationId, savedAt = savedAt))
            true
        }
    }
}
