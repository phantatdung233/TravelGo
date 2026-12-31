package com.travelgo.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.travelgo.app.core.database.entity.FavoritePlaceEntity
import com.travelgo.app.core.database.entity.toDomain
import com.travelgo.app.core.database.entity.toEntity
import com.travelgo.app.core.model.LEGACY_WORK_LABEL
import com.travelgo.app.core.model.RESERVED_FAVORITE_LABELS
import com.travelgo.app.core.model.WORK_LABEL
import com.travelgo.app.core.model.assignReservedLabel as applyReservedLabelRule
import com.travelgo.app.core.model.normalizeFavoriteLabel
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoritePlaceDao {
    @Query("SELECT * FROM favorite_places ORDER BY createdAt ASC, id ASC")
    fun observeAll(): Flow<List<FavoritePlaceEntity>>

    @Query("SELECT * FROM favorite_places ORDER BY createdAt ASC, id ASC")
    suspend fun getAll(): List<FavoritePlaceEntity>

    @Query("SELECT * FROM favorite_places WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): FavoritePlaceEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: FavoritePlaceEntity): Long

    @Update
    suspend fun update(entity: FavoritePlaceEntity)

    @Query("DELETE FROM favorite_places WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE favorite_places SET label = NULL WHERE label = :label")
    suspend fun clearLabel(label: String)

    @Query("UPDATE favorite_places SET label = NULL WHERE label = :label AND id != :excludeId")
    suspend fun clearLabelExcept(label: String, excludeId: Long)

    @Transaction
    suspend fun insertWithReservedLabel(entity: FavoritePlaceEntity): Long {
        val normalizedLabel = normalizeFavoriteLabel(entity.label)
        if (normalizedLabel in RESERVED_FAVORITE_LABELS && normalizedLabel != null) {
            // Đảm bảo không còn bản ghi cũ nào giữ nhãn dành riêng trước khi chèn bản ghi mới
            clearLabel(normalizedLabel)
            if (normalizedLabel == WORK_LABEL) {
                clearLabel(LEGACY_WORK_LABEL)
            }
        }
        return insert(entity.copy(label = normalizedLabel))
    }

    @Transaction
    suspend fun updateWithReservedLabel(entity: FavoritePlaceEntity) {
        val normalizedLabel = normalizeFavoriteLabel(entity.label)
        if (normalizedLabel in RESERVED_FAVORITE_LABELS && normalizedLabel != null) {
            clearLabelExcept(normalizedLabel, entity.id)
            if (normalizedLabel == WORK_LABEL) {
                clearLabelExcept(LEGACY_WORK_LABEL, entity.id)
            }
        }
        update(entity.copy(label = normalizedLabel))
    }

    @Transaction
    suspend fun assignReservedLabel(placeId: Long, label: String?) {
        val current = getAll()
        val updated = applyReservedLabelRule(
            places = current.map { it.toDomain() },
            placeId = placeId,
            label = label
        )
        val originalById = current.associateBy { it.id }
        // Gỡ nhãn cũ trước, sau đó gán nhãn mới để giữ bất biến nhãn dành riêng duy nhất
        val changed = updated.filter { candidate ->
            val old = originalById[candidate.id]
            old != null && old.label != candidate.label
        }
        val cleared = changed.filter { it.label == null }
        val assigned = changed.filter { it.label != null }
        cleared.forEach { update(it.toEntity()) }
        assigned.forEach { update(it.toEntity()) }
    }
}
