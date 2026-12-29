package com.amed.clinic.data.repository

import androidx.room.withTransaction
import com.amed.clinic.data.local.db.AMedDatabase
import com.amed.clinic.data.local.db.entities.AuditLogEntity
import com.amed.clinic.domain.model.AppResult
import com.amed.clinic.domain.model.AuditActions
import kotlinx.coroutines.flow.Flow

/**
 * Coordinates safe 1-tap removal of starter `is_sample = true` rows and 30-day Recycle Bin purge.
 */
class MaintenanceRepository(private val db: AMedDatabase) {

    fun observeSamplePatientCount(): Flow<Int> = db.patientDao().observeSampleCount()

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
