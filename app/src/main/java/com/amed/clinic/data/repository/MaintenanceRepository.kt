package com.amed.clinic.data.repository

import androidx.room.withTransaction
import com.amed.clinic.data.local.db.AMedDatabase
import com.amed.clinic.data.local.db.entities.AuditLogEntity
import com.amed.clinic.data.local.db.entities.ClinicExpenseEntity
import com.amed.clinic.data.local.db.entities.MedicineEntity
import com.amed.clinic.data.local.db.entities.PatientEntity
import com.amed.clinic.data.local.db.entities.VisitEntity
import com.amed.clinic.domain.model.ActorRoles
import com.amed.clinic.domain.model.AppResult
import com.amed.clinic.domain.model.AuditActions
import kotlinx.coroutines.flow.Flow

/**
 * Coordinates safe 1-tap removal of starter `is_sample = true` rows and 30-day Recycle Bin management.
 */
class MaintenanceRepository(private val db: AMedDatabase) {

    fun observeSamplePatientCount(): Flow<Int> = db.patientDao().observeSampleCount()
    fun observeDeletedPatients(): Flow<List<PatientEntity>> = db.patientDao().observeDeleted()
    fun observeDeletedMedicines(): Flow<List<MedicineEntity>> = db.medicineDao().observeDeleted()
    fun observeDeletedVisits(): Flow<List<VisitEntity>> = db.visitDao().observeDeleted()
    fun observeDeletedExpenses(): Flow<List<ClinicExpenseEntity>> = db.clinicExpenseDao().observeDeleted()

    suspend fun restorePatient(id: Long, actorRole: String = ActorRoles.OWNER): AppResult<Unit> = runCatching {
        val now = System.currentTimeMillis()
        db.withTransaction {
            db.patientDao().restore(id, now)
            db.auditLogDao().insert(
                AuditLogEntity(entityType = "PATIENT", entityId = id, action = AuditActions.RESTORE, summaryNote = "Restored from Recycle Bin", actorRole = actorRole, timestamp = now)
            )
        }
    }.fold(onSuccess = { AppResult.Success(Unit) }, onFailure = { AppResult.Error("Patient restore nahi ho saka.", it) })

    suspend fun restoreMedicine(id: Long, actorRole: String = ActorRoles.OWNER): AppResult<Unit> = runCatching {
        val now = System.currentTimeMillis()
        db.withTransaction {
            db.medicineDao().restore(id, now)
            db.auditLogDao().insert(
                AuditLogEntity(entityType = "MEDICINE", entityId = id, action = AuditActions.RESTORE, summaryNote = "Restored from Recycle Bin", actorRole = actorRole, timestamp = now)
            )
        }
    }.fold(onSuccess = { AppResult.Success(Unit) }, onFailure = { AppResult.Error("Dawa restore nahi ho saki.", it) })

    suspend fun restoreVisit(id: Long, actorRole: String = ActorRoles.OWNER): AppResult<Unit> = runCatching {
        val now = System.currentTimeMillis()
        db.withTransaction {
            db.visitDao().restore(id, now)
            db.auditLogDao().insert(
                AuditLogEntity(entityType = "VISIT", entityId = id, action = AuditActions.RESTORE, summaryNote = "Visit restored from Recycle Bin", actorRole = actorRole, timestamp = now)
            )
        }
    }.fold(onSuccess = { AppResult.Success(Unit) }, onFailure = { AppResult.Error("Visit restore nahi ho saki.", it) })

    suspend fun restoreExpense(id: Long, actorRole: String = ActorRoles.OWNER): AppResult<Unit> = runCatching {
        val now = System.currentTimeMillis()
        db.withTransaction {
            db.clinicExpenseDao().restore(id, now)
            db.auditLogDao().insert(
                AuditLogEntity(entityType = "EXPENSE", entityId = id, action = AuditActions.RESTORE, summaryNote = "Expense restored from Recycle Bin", actorRole = actorRole, timestamp = now)
            )
        }
    }.fold(onSuccess = { AppResult.Success(Unit) }, onFailure = { AppResult.Error("Kharcha restore nahi ho saka.", it) })

    suspend fun removeSampleDataOnly(actorRole: String): AppResult<Unit> = runCatching {
        val now = System.currentTimeMillis()
        db.withTransaction {
            db.udhaarLedgerDao().purgeSampleEntriesOnly()
            db.visitDao().purgeSampleRows()
            db.patientDao().purgeSampleRows()
            db.auditLogDao().insert(
                AuditLogEntity(
                    entityType = "SYSTEM",
                    entityId = 0L,
                    action = AuditActions.PURGE,
                    summaryNote = "Starter sample data removed",
                    actorRole = actorRole,
                    timestamp = now
                )
            )
        }
    }.fold(
        onSuccess = { AppResult.Success(Unit) },
        onFailure = { AppResult.Error("Sample data hatane me dikkat aayi.", it) }
    )

    suspend fun purgeExpiredRecycleBin(): AppResult<Unit> = runCatching {
        val cutoffMs = System.currentTimeMillis() - THIRTY_DAYS_MS
        db.withTransaction {
            db.clinicExpenseDao().purgeExpiredDeleted(cutoffMs)
            // Visits/patients with immutable ledgers are only hard-purged if safely unreferenced.
        }
    }.fold(
        onSuccess = { AppResult.Success(Unit) },
        onFailure = { AppResult.Error("Purana recycle bin data saaf nahi ho saka.", it) }
    )

    companion object {
        const val THIRTY_DAYS_MS: Long = 30L * 24L * 60L * 60L * 1000L
    }
}
