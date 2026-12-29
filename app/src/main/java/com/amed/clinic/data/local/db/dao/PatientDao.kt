package com.amed.clinic.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.amed.clinic.data.local.db.entities.PatientEntity
import kotlinx.coroutines.flow.Flow

data class PatientWithBalance(
    val id: Long,
    val name: String,
    val phone: String?,
    val guardianName: String?,
    val villageArea: String?,
    val age: Int?,
    val gender: String?,
    val udhaarBalancePaise: Long,
    val isSample: Boolean,
    val lastVisitDate: Long?
)

@Dao
interface PatientDao {
    @Insert
    suspend fun insert(patient: PatientEntity): Long

    @Update
    suspend fun update(patient: PatientEntity)

    @Query("SELECT * FROM patients WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): PatientEntity?

    @Query("SELECT * FROM patients WHERE is_deleted = 0 ORDER BY name COLLATE NOCASE ASC LIMIT :limit OFFSET :offset")
    suspend fun getPaged(limit: Int, offset: Int): List<PatientEntity>

    @Query("SELECT * FROM patients WHERE is_deleted = 0 ORDER BY updated_at DESC")
    fun observeAllActive(): Flow<List<PatientEntity>>

    @Query(
        """
        SELECT p.id, p.name, p.phone, p.guardian_name AS guardianName,
               p.village_area AS villageArea, p.age, p.gender, p.is_sample AS isSample,
               COALESCE((SELECT SUM(u.delta_paise) FROM udhaar_ledger u WHERE u.patient_id = p.id), 0) AS udhaarBalancePaise,
               (SELECT MAX(v.visit_date) FROM visits v WHERE v.patient_id = p.id AND v.is_deleted = 0) AS lastVisitDate
        FROM patients p
        WHERE p.is_deleted = 0
        ORDER BY p.updated_at DESC
        """
    )
    fun observeAllWithBalance(): Flow<List<PatientWithBalance>>

    @Query("SELECT * FROM patients WHERE is_deleted = 1 ORDER BY deleted_at DESC")
    fun observeDeleted(): Flow<List<PatientEntity>>

    @Query("SELECT COUNT(*) FROM patients WHERE is_deleted = 0")
    suspend fun countActive(): Int

    @Query("SELECT COUNT(*) FROM patients WHERE is_sample = 1")
    fun observeSampleCount(): Flow<Int>

    @Query("UPDATE patients SET is_deleted = 1, deleted_at = :deletedAt, updated_at = :deletedAt WHERE id = :id")
    suspend fun softDelete(id: Long, deletedAt: Long)

    @Query("UPDATE patients SET is_deleted = 0, deleted_at = NULL, updated_at = :now WHERE id = :id")
    suspend fun restore(id: Long, now: Long)

    @Query("DELETE FROM patients WHERE is_sample = 1")
    suspend fun purgeSampleRows()

    @Query("DELETE FROM patients WHERE is_deleted = 1 AND deleted_at IS NOT NULL AND deleted_at < :cutoffMs")
    suspend fun purgeExpiredDeleted(cutoffMs: Long)
}
