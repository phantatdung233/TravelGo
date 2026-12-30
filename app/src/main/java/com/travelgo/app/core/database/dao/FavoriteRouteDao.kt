package com.travelgo.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.travelgo.app.core.database.entity.FavoriteRouteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteRouteDao {
    @Query("SELECT routeId FROM favorite_routes ORDER BY savedAt DESC, routeId ASC")
    fun observeSavedRouteIds(): Flow<List<Int>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorite_routes WHERE routeId = :routeId)")
    suspend fun isSaved(routeId: Int): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: FavoriteRouteEntity)

    @Query("DELETE FROM favorite_routes WHERE routeId = :routeId")
    suspend fun deleteByRouteId(routeId: Int)

    @Transaction
    suspend fun toggle(routeId: Int, savedAt: Long): Boolean {
        return if (isSaved(routeId)) {
            deleteByRouteId(routeId)
            false
        } else {
            insert(FavoriteRouteEntity(routeId = routeId, savedAt = savedAt))
            true
        }
    }
}
