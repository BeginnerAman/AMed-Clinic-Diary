package com.amed.clinic.data.local.db.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * IMMUTABLE passbook-style ledger for every medicine stock change.
 * Never UPDATE or DELETE rows; always append reversing entries.
 */
@Entity(
    tableName = "stock_ledger",
    foreignKeys = [
        ForeignKey(
            entity = MedicineEntity::class,
            parentColumns = ["id"],
            childColumns = ["medicine_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["medicine_id", "entry_timestamp"]),
        Index(value = ["ref_visit_id"])
    ]
)
data class StockLedgerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "medicine_id") val medicineId: Long,
    @ColumnInfo(name = "batch_id") val batchId: Long? = null,
    @ColumnInfo(name = "delta_units") val deltaUnits: Int,
    @ColumnInfo(name = "balance_after_units") val balanceAfterUnits: Int,
    @ColumnInfo(name = "reason") val reason: String,
    @ColumnInfo(name = "ref_visit_id") val refVisitId: Long? = null,
    @ColumnInfo(name = "note") val note: String? = null,
    @ColumnInfo(name = "entry_timestamp") val entryTimestamp: Long,
    @ColumnInfo(name = "actor_role") val actorRole: String = "OWNER"
)

/**
 * IMMUTABLE passbook-style ledger for patient Udhaar dues and repayments.
 * Positive `delta_paise` = new due added; negative = payment or return credit.
 */
@Entity(
    tableName = "udhaar_ledger",
    foreignKeys = [
        ForeignKey(
            entity = PatientEntity::class,
            parentColumns = ["id"],
            childColumns = ["patient_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["patient_id", "entry_timestamp"]),
        Index(value = ["entry_date"]),
        Index(value = ["visit_id"])
    ]
)
data class UdhaarLedgerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "patient_id") val patientId: Long,
    @ColumnInfo(name = "visit_id") val visitId: Long? = null,
    @ColumnInfo(name = "delta_paise") val deltaPaise: Long,
    @ColumnInfo(name = "balance_after_paise") val balanceAfterPaise: Long,
    @ColumnInfo(name = "entry_type") val entryType: String,
    @ColumnInfo(name = "payment_mode") val paymentMode: String,
    @ColumnInfo(name = "entry_date") val entryDate: Long,
    @ColumnInfo(name = "note") val note: String? = null,
    @ColumnInfo(name = "is_sample") val isSample: Boolean = false,
    @ColumnInfo(name = "entry_timestamp") val entryTimestamp: Long,
    @ColumnInfo(name = "actor_role") val actorRole: String = "OWNER"
)

/**
 * IMMUTABLE passbook-style ledger for wholesaler/agency Udhaar.
 */
@Entity(
    tableName = "wholesaler_ledger",
    foreignKeys = [
        ForeignKey(
            entity = WholesalerEntity::class,
            parentColumns = ["id"],
            childColumns = ["wholesaler_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["wholesaler_id", "entry_timestamp"]),
        Index(value = ["entry_date"])
    ]
)
data class WholesalerLedgerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "wholesaler_id") val wholesalerId: Long,
    @ColumnInfo(name = "delta_paise") val deltaPaise: Long,
    @ColumnInfo(name = "balance_after_paise") val balanceAfterPaise: Long,
    @ColumnInfo(name = "entry_type") val entryType: String,
    @ColumnInfo(name = "payment_mode") val paymentMode: String,
    @ColumnInfo(name = "bill_ref") val billRef: String? = null,
    @ColumnInfo(name = "bill_photo_path") val billPhotoPath: String? = null,
    @ColumnInfo(name = "entry_date") val entryDate: Long,
    @ColumnInfo(name = "note") val note: String? = null,
    @ColumnInfo(name = "entry_timestamp") val entryTimestamp: Long
)
