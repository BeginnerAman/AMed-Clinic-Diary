package com.amed.clinic.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.amed.clinic.data.local.db.entities.ClinicExpenseEntity
import com.amed.clinic.data.local.db.entities.DraftEntryEntity
import com.amed.clinic.data.local.db.entities.WholesalerEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WholesalerDao {
    @Insert
    suspend fun insert(wholesaler: WholesalerEntity): Long

    @Update
    suspend fun update(wholesaler: WholesalerEntity)

    @Query("SELECT * FROM wholesalers WHERE is_deleted = 0 ORDER BY name COLLATE NOCASE ASC")
    fun observeAllActive(): Flow<List<WholesalerEntity>>

    @Query("UPDATE wholesalers SET is_deleted = 1, deleted_at = :deletedAt, updated_at = :deletedAt WHERE id = :id")
    suspend fun softDelete(id: Long, deletedAt: Long)
}

@Dao
interface ClinicExpenseDao {
    @Insert
    suspend fun insert(expense: ClinicExpenseEntity): Long

    @Update
    suspend fun update(expense: ClinicExpenseEntity)

    @Query("SELECT * FROM clinic_expenses WHERE is_deleted = 0 AND expense_date BETWEEN :startEpochDay AND :endEpochDay ORDER BY expense_date DESC, created_at DESC")
    fun observeForPeriod(startEpochDay: Long, endEpochDay: Long): Flow<List<ClinicExpenseEntity>>

    @Query("SELECT COALESCE(SUM(amount_paise), 0) FROM clinic_expenses WHERE is_deleted = 0 AND expense_date BETWEEN :startEpochDay AND :endEpochDay")
    fun observeTotalForPeriod(startEpochDay: Long, endEpochDay: Long): Flow<Long>

    @Query("SELECT * FROM clinic_expenses WHERE is_deleted = 1 ORDER BY deleted_at DESC")
    fun observeDeleted(): Flow<List<ClinicExpenseEntity>>

    @Query("UPDATE clinic_expenses SET is_deleted = 1, deleted_at = :deletedAt, updated_at = :deletedAt WHERE id = :id")
    suspend fun softDelete(id: Long, deletedAt: Long)

    @Query("UPDATE clinic_expenses SET is_deleted = 0, deleted_at = NULL, updated_at = :now WHERE id = :id")
    suspend fun restore(id: Long, now: Long)

    @Query("DELETE FROM clinic_expenses WHERE is_deleted = 1 AND deleted_at IS NOT NULL AND deleted_at < :cutoffMs")
    suspend fun purgeExpiredDeleted(cutoffMs: Long)
}

@Dao
interface DraftDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(draft: DraftEntryEntity)

    @Query("SELECT * FROM draft_entries WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DraftEntryEntity?

    @Query("DELETE FROM draft_entries WHERE id = :id")
    suspend fun deleteById(id: String)
}
