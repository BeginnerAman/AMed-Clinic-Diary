package com.amed.clinic.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.amed.clinic.data.local.db.entities.MedicineBatchEntity
import com.amed.clinic.data.local.db.entities.MedicineEntity
import kotlinx.coroutines.flow.Flow

data class MedicineWithStock(
    val id: Long,
    val name: String,
    val genericName: String?,
    val unitType: String,
    val unitsPerStrip: Int,
    val stripSellPricePaise: Long,
    val unitSellPricePaise: Long,
    val stripBuyPricePaise: Long,
    val lowStockThresholdUnits: Int,
    val totalUnitsRemaining: Int,
    val earliestExpiryDate: Long?,
    val hasExpiredStock: Boolean,
    val isSample: Boolean
)

@Dao
interface MedicineDao {
    @Insert
    suspend fun insertMedicine(medicine: MedicineEntity): Long

    @Insert
    suspend fun insertMedicines(medicines: List<MedicineEntity>): List<Long>

    @Update
    suspend fun updateMedicine(medicine: MedicineEntity)

    @Query("SELECT * FROM medicines WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): MedicineEntity?

    @Query("SELECT * FROM medicines WHERE name_normalized = :normalized AND is_deleted = 0 LIMIT 1")
    suspend fun getByNormalizedName(normalized: String): MedicineEntity?

    @Query("SELECT COUNT(*) FROM medicines")
    suspend fun countAll(): Int

    @Query(
        """
        SELECT m.id, m.name, m.generic_name AS genericName, m.unit_type AS unitType,
               m.units_per_strip AS unitsPerStrip,
               m.strip_sell_price_paise AS stripSellPricePaise,
               m.unit_sell_price_paise AS unitSellPricePaise,
               m.strip_buy_price_paise AS stripBuyPricePaise,
               m.low_stock_threshold_units AS lowStockThresholdUnits,
               m.is_sample AS isSample,
               COALESCE((SELECT SUM(b.qty_remaining_units) FROM medicine_batches b WHERE b.medicine_id = m.id AND b.is_deleted = 0), 0) AS totalUnitsRemaining,
               (SELECT MIN(b.expiry_date) FROM medicine_batches b WHERE b.medicine_id = m.id AND b.is_deleted = 0 AND b.qty_remaining_units > 0 AND b.expiry_date IS NOT NULL) AS earliestExpiryDate,
               EXISTS(SELECT 1 FROM medicine_batches b WHERE b.medicine_id = m.id AND b.is_deleted = 0 AND b.qty_remaining_units > 0 AND b.expiry_date IS NOT NULL AND b.expiry_date < :todayEpochDay) AS hasExpiredStock
        FROM medicines m
        WHERE m.is_deleted = 0
        ORDER BY m.name COLLATE NOCASE ASC
        """
    )
    fun observeAllWithStock(todayEpochDay: Long): Flow<List<MedicineWithStock>>

    @Query("SELECT * FROM medicines WHERE is_deleted = 1 ORDER BY deleted_at DESC")
    fun observeDeleted(): Flow<List<MedicineEntity>>

    @Query("UPDATE medicines SET is_deleted = 1, deleted_at = :deletedAt, updated_at = :deletedAt WHERE id = :id")
    suspend fun softDelete(id: Long, deletedAt: Long)

    @Query("UPDATE medicines SET is_deleted = 0, deleted_at = NULL, updated_at = :now WHERE id = :id")
    suspend fun restore(id: Long, now: Long)

    @Insert
    suspend fun insertBatch(batch: MedicineBatchEntity): Long

    @Insert
    suspend fun insertBatches(batches: List<MedicineBatchEntity>)

    @Query("SELECT * FROM medicine_batches WHERE id = :batchId LIMIT 1")
    suspend fun getBatchById(batchId: Long): MedicineBatchEntity?

    @Query("SELECT * FROM medicine_batches WHERE medicine_id = :medicineId AND is_deleted = 0 ORDER BY CASE WHEN expiry_date IS NULL THEN 1 ELSE 0 END, expiry_date ASC, received_at ASC")
    suspend fun getActiveBatchesForMedicine(medicineId: Long): List<MedicineBatchEntity>

    @Query("SELECT * FROM medicine_batches WHERE medicine_id = :medicineId AND is_deleted = 0 ORDER BY CASE WHEN expiry_date IS NULL THEN 1 ELSE 0 END, expiry_date ASC, received_at ASC")
    fun observeActiveBatchesForMedicine(medicineId: Long): Flow<List<MedicineBatchEntity>>

    @Query("UPDATE medicine_batches SET qty_remaining_units = qty_remaining_units + :deltaUnits, updated_at = :now WHERE id = :batchId")
    suspend fun adjustBatchQty(batchId: Long, deltaUnits: Int, now: Long)

    @Query("SELECT COALESCE(SUM(qty_remaining_units), 0) FROM medicine_batches WHERE medicine_id = :medicineId AND is_deleted = 0")
    suspend fun getTotalStockUnits(medicineId: Long): Int

    @Query("SELECT COUNT(*) FROM medicine_batches WHERE batch_number = 'OPENING' AND is_deleted = 0 AND qty_remaining_units > 0")
    fun observeStarterOpeningBatchCount(): Flow<Int>

    @Query("SELECT * FROM medicine_batches WHERE batch_number = 'OPENING' AND is_deleted = 0 AND qty_remaining_units > 0")
    suspend fun getStarterOpeningBatches(): List<MedicineBatchEntity>
}
