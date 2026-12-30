package com.amed.clinic.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.amed.clinic.data.local.db.entities.VisitEntity
import com.amed.clinic.data.local.db.entities.VisitItemEntity
import kotlinx.coroutines.flow.Flow

data class VisitWithPatient(
    val id: Long,
    val patientId: Long,
    val patientName: String,
    val patientVillage: String?,
    val visitDate: Long,
    val visitTimestamp: Long,
    val complaintNote: String?,
    val totalAmountPaise: Long,
    val discountPaise: Long,
    val netAmountPaise: Long,
    val paidCashPaise: Long,
    val paidUpiPaise: Long,
    val udhaarPaise: Long,
    val isFree: Boolean,
    val paymentSummaryMode: String,
    val entryType: String,
    val isSample: Boolean
)

data class PeriodTotals(
    val totalEarningsPaise: Long,
    val cashCollectedPaise: Long,
    val upiCollectedPaise: Long,
    val udhaarGivenPaise: Long,
    val visitCount: Int
)

@Dao
interface VisitDao {
    @Insert
    suspend fun insertVisit(visit: VisitEntity): Long

    @Update
    suspend fun updateVisit(visit: VisitEntity)

    @Insert
    suspend fun insertItems(items: List<VisitItemEntity>)

    @Query("SELECT * FROM visits WHERE id = :id LIMIT 1")
    suspend fun getVisitById(id: Long): VisitEntity?

    @Query("SELECT * FROM visit_items WHERE visit_id = :visitId ORDER BY id ASC")
    suspend fun getItemsForVisit(visitId: Long): List<VisitItemEntity>

    @Query("UPDATE visit_items SET returned_qty_units = returned_qty_units + :returnQty WHERE id = :itemId")
    suspend fun incrementReturnedQty(itemId: Long, returnQty: Int)

    @Query(
        """
        SELECT v.id, v.patient_id AS patientId, p.name AS patientName,
               p.village_area AS patientVillage, v.visit_date AS visitDate,
               v.visit_timestamp AS visitTimestamp, v.complaint_note AS complaintNote,
               v.total_amount_paise AS totalAmountPaise, v.discount_paise AS discountPaise,
               v.net_amount_paise AS netAmountPaise, v.paid_cash_paise AS paidCashPaise,
               v.paid_upi_paise AS paidUpiPaise, v.udhaar_paise AS udhaarPaise,
               v.is_free AS isFree, v.payment_summary_mode AS paymentSummaryMode,
               v.entry_type AS entryType, v.is_sample AS isSample
        FROM visits v
        INNER JOIN patients p ON p.id = v.patient_id
        WHERE v.is_deleted = 0 AND v.visit_date = :epochDay
        ORDER BY v.visit_timestamp DESC
        """
    )
    fun observeVisitsForDate(epochDay: Long): Flow<List<VisitWithPatient>>

    @Query(
        """
        SELECT * FROM visits
        WHERE patient_id = :patientId AND is_deleted = 0
        ORDER BY visit_date DESC, visit_timestamp DESC
        """
    )
    fun observeVisitsForPatient(patientId: Long): Flow<List<VisitEntity>>

    @Query(
        """
        SELECT * FROM visits
        WHERE patient_id = :patientId AND is_deleted = 0 AND entry_type = 'VISIT'
        ORDER BY visit_date DESC, visit_timestamp DESC
        LIMIT 1
        """
    )
    suspend fun getLatestVisitForPatient(patientId: Long): VisitEntity?

    @Query(
        """
        SELECT COALESCE(SUM(net_amount_paise), 0) AS totalEarningsPaise,
               COALESCE(SUM(paid_cash_paise), 0) AS cashCollectedPaise,
               COALESCE(SUM(paid_upi_paise), 0) AS upiCollectedPaise,
               COALESCE(SUM(udhaar_paise), 0) AS udhaarGivenPaise,
               COUNT(*) AS visitCount
        FROM visits
        WHERE is_deleted = 0 AND visit_date BETWEEN :startEpochDay AND :endEpochDay
        """
    )
    fun observePeriodTotals(startEpochDay: Long, endEpochDay: Long): Flow<PeriodTotals>

    @Query("SELECT * FROM visits WHERE is_deleted = 1 ORDER BY deleted_at DESC")
    fun observeDeleted(): Flow<List<VisitEntity>>

    @Query("SELECT COUNT(*) FROM visits WHERE is_deleted = 0")
    suspend fun countActive(): Int

    @Query("SELECT COUNT(*) FROM visits WHERE is_deleted = 0 AND is_sample = 0")
    fun observeNonSampleActiveCount(): Flow<Int>

    @Query("UPDATE visits SET is_deleted = 1, deleted_at = :deletedAt, updated_at = :deletedAt WHERE id = :id")
    suspend fun softDelete(id: Long, deletedAt: Long)

    @Query("UPDATE visits SET is_deleted = 0, deleted_at = NULL, updated_at = :now WHERE id = :id")
    suspend fun restore(id: Long, now: Long)

    @Query("DELETE FROM visits WHERE is_sample = 1")
    suspend fun purgeSampleRows()

    @Query("DELETE FROM visits WHERE is_deleted = 1 AND deleted_at IS NOT NULL AND deleted_at < :cutoffMs")
    suspend fun purgeExpiredDeleted(cutoffMs: Long)
}
