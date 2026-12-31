package com.travelgo.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.travelgo.app.core.database.entity.SearchHistoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY searchedAtMillis DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<SearchHistoryEntity>>

    @Query("DELETE FROM search_history WHERE pairKey = :pairKey")
    suspend fun deleteByPairKey(pairKey: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SearchHistoryEntity): Long

    @Query(
        """
        DELETE FROM search_history
        WHERE id NOT IN (
            SELECT id FROM search_history
            ORDER BY searchedAtMillis DESC, id DESC
            LIMIT :limit
        )
        """
    )
    suspend fun trimToLatest(limit: Int)

    @Query("DELETE FROM search_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM search_history")
    suspend fun clearAll()

    @Transaction
    suspend fun recordEntry(entity: SearchHistoryEntity, maxEntries: Int) {
        deleteByPairKey(entity.pairKey)
        insert(entity)
        trimToLatest(maxEntries)
    }
}
