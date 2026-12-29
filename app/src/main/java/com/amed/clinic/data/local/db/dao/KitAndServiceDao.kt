package com.amed.clinic.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.amed.clinic.data.local.db.entities.ComboKitEntity
import com.amed.clinic.data.local.db.entities.ComboKitItemEntity
import com.amed.clinic.data.local.db.entities.QuickServiceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface QuickServiceDao {
    @Insert
    suspend fun insert(service: QuickServiceEntity): Long

    @Insert
    suspend fun insertAll(services: List<QuickServiceEntity>)

    @Update
    suspend fun update(service: QuickServiceEntity)

    @Query("SELECT * FROM quick_services WHERE is_deleted = 0 ORDER BY sort_order ASC, name COLLATE NOCASE ASC")
    fun observeAllActive(): Flow<List<QuickServiceEntity>>

    @Query("SELECT * FROM quick_services WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): QuickServiceEntity?

    @Query("SELECT COUNT(*) FROM quick_services")
    suspend fun countAll(): Int

    @Query("UPDATE quick_services SET is_deleted = 1, deleted_at = :deletedAt, updated_at = :deletedAt WHERE id = :id")
    suspend fun softDelete(id: Long, deletedAt: Long)
}

@Dao
interface ComboKitDao {
    @Insert
    suspend fun insertKit(kit: ComboKitEntity): Long

    @Update
    suspend fun updateKit(kit: ComboKitEntity)

    @Insert
    suspend fun insertItems(items: List<ComboKitItemEntity>)

    @Query("DELETE FROM combo_kit_items WHERE kit_id = :kitId")
    suspend fun clearItemsForKit(kitId: Long)

    @Query("SELECT * FROM combo_kits WHERE is_deleted = 0 ORDER BY sort_order ASC, name COLLATE NOCASE ASC")
    fun observeAllActive(): Flow<List<ComboKitEntity>>

    @Query("SELECT * FROM combo_kit_items WHERE kit_id = :kitId")
    suspend fun getItemsForKit(kitId: Long): List<ComboKitItemEntity>

    @Query("SELECT COUNT(*) FROM combo_kits")
    suspend fun countAll(): Int

    @Query("UPDATE combo_kits SET is_deleted = 1, deleted_at = :deletedAt, updated_at = :deletedAt WHERE id = :id")
    suspend fun softDelete(id: Long, deletedAt: Long)
}
