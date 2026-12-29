package com.amed.clinic.data.local.db.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "clinic_expenses",
    indices = [
        Index(value = ["expense_date"]),
        Index(value = ["is_deleted"])
    ]
)
data class ClinicExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "category") val category: String,
    @ColumnInfo(name = "description") val description: String,
    @ColumnInfo(name = "amount_paise") val amountPaise: Long,
    @ColumnInfo(name = "payment_mode") val paymentMode: String = "CASH",
    @ColumnInfo(name = "expense_date") val expenseDate: Long,
    @ColumnInfo(name = "is_deleted") val isDeleted: Boolean = false,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

@Entity(
    tableName = "audit_log",
    indices = [
        Index(value = ["entity_type", "entity_id"]),
        Index(value = ["timestamp"])
    ]
)
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "entity_type") val entityType: String,
    @ColumnInfo(name = "entity_id") val entityId: Long,
    @ColumnInfo(name = "action") val action: String,
    @ColumnInfo(name = "summary_note") val summaryNote: String,
    @ColumnInfo(name = "actor_role") val actorRole: String = "OWNER",
    @ColumnInfo(name = "timestamp") val timestamp: Long
)

@Entity(tableName = "draft_entries")
data class DraftEntryEntity(
    @PrimaryKey
    @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "payload_json") val payloadJson: String,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
) {
    companion object {
        const val ACTIVE_VISIT_DRAFT_ID = "active_visit_draft"
    }
}
