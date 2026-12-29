package com.amed.clinic.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.amed.clinic.data.local.db.entities.AuditLogEntity
import com.amed.clinic.data.local.db.entities.StockLedgerEntity
import com.amed.clinic.data.local.db.entities.UdhaarLedgerEntity
import com.amed.clinic.data.local.db.entities.WholesalerLedgerEntity
import kotlinx.coroutines.flow.Flow

/**
 * IMMUTABLE passbook DAOs: strictly INSERT and QUERY only.
 * Never UPDATE or DELETE ledger history.
 */
@Dao
interface StockLedgerDao {
    @Insert
    suspend fun insert(entry: StockLedgerEntity): Long

    @Query("SELECT * FROM stock_ledger WHERE medicine_id = :medicineId ORDER BY entry_timestamp DESC LIMIT :limit OFFSET :offset")
    fun observeForMedicine(medicineId: Long, limit: Int = 100, offset: Int = 0): Flow<List<StockLedgerEntity>>
}

@Dao
interface UdhaarLedgerDao {
    @Insert
    suspend fun insert(entry: UdhaarLedgerEntity): Long

    @Query("SELECT COALESCE(SUM(delta_paise), 0) FROM udhaar_ledger WHERE patient_id = :patientId")
    suspend fun getBalanceForPatient(patientId: Long): Long

    @Query("SELECT COALESCE(SUM(delta_paise), 0) FROM udhaar_ledger WHERE patient_id = :patientId")
    fun observeBalanceForPatient(patientId: Long): Flow<Long>

    @Query("SELECT * FROM udhaar_ledger WHERE patient_id = :patientId ORDER BY entry_timestamp DESC, id DESC")
    fun observePassbookForPatient(patientId: Long): Flow<List<UdhaarLedgerEntity>>

    @Query(
        """
        SELECT COALESCE(SUM(-delta_paise), 0)
        FROM udhaar_ledger
        WHERE entry_type = 'REPAYMENT' AND entry_date BETWEEN :startEpochDay AND :endEpochDay
        """
    )
    fun observeRepaymentsForPeriod(startEpochDay: Long, endEpochDay: Long): Flow<Long>

    @Query("SELECT COALESCE(SUM(delta_paise), 0) FROM udhaar_ledger")
    fun observeTotalOutstanding(): Flow<Long>

    // Used strictly by 1-tap starter sample data cleanup.
    @Query("DELETE FROM udhaar_ledger WHERE is_sample = 1")
    suspend fun purgeSampleEntriesOnly()
}

@Dao
interface WholesalerLedgerDao {
    @Insert
    suspend fun insert(entry: WholesalerLedgerEntity): Long

    @Query("SELECT COALESCE(SUM(delta_paise), 0) FROM wholesaler_ledger WHERE wholesaler_id = :wholesalerId")
    suspend fun getBalanceForWholesaler(wholesalerId: Long): Long

    @Query("SELECT * FROM wholesaler_ledger WHERE wholesaler_id = :wholesalerId ORDER BY entry_timestamp DESC, id DESC")
    fun observePassbook(wholesalerId: Long): Flow<List<WholesalerLedgerEntity>>

    @Query("SELECT COALESCE(SUM(delta_paise), 0) FROM wholesaler_ledger")
    fun observeTotalOutstanding(): Flow<Long>
}

@Dao
interface AuditLogDao {
    @Insert
    suspend fun insert(entry: AuditLogEntity): Long

    @Query("SELECT * FROM audit_log WHERE entity_type = :entityType AND entity_id = :entityId ORDER BY timestamp DESC")
    fun observeForEntity(entityType: String, entityId: Long): Flow<List<AuditLogEntity>>
}
