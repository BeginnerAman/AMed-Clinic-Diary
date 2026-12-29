package com.amed.clinic.data.local.db.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "visits",
    foreignKeys = [
        ForeignKey(
            entity = PatientEntity::class,
            parentColumns = ["id"],
            childColumns = ["patient_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["patient_id"]),
        Index(value = ["visit_date"]),
        Index(value = ["is_deleted", "visit_date"])
    ]
)
data class VisitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "patient_id") val patientId: Long,
    @ColumnInfo(name = "visit_date") val visitDate: Long,
    @ColumnInfo(name = "visit_timestamp") val visitTimestamp: Long,
    @ColumnInfo(name = "complaint_note") val complaintNote: String? = null,
    @ColumnInfo(name = "total_amount_paise") val totalAmountPaise: Long,
    @ColumnInfo(name = "discount_paise") val discountPaise: Long = 0L,
    @ColumnInfo(name = "net_amount_paise") val netAmountPaise: Long,
    @ColumnInfo(name = "paid_cash_paise") val paidCashPaise: Long = 0L,
    @ColumnInfo(name = "paid_upi_paise") val paidUpiPaise: Long = 0L,
    @ColumnInfo(name = "udhaar_paise") val udhaarPaise: Long = 0L,
    @ColumnInfo(name = "is_free") val isFree: Boolean = false,
    @ColumnInfo(name = "payment_summary_mode") val paymentSummaryMode: String,
    @ColumnInfo(name = "entry_type") val entryType: String = "VISIT",
    @ColumnInfo(name = "parent_visit_id") val parentVisitId: Long? = null,
    @ColumnInfo(name = "bill_photo_path") val billPhotoPath: String? = null,
    @ColumnInfo(name = "edit_note") val editNote: String? = null,
    @ColumnInfo(name = "is_sample") val isSample: Boolean = false,
    @ColumnInfo(name = "is_deleted") val isDeleted: Boolean = false,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

@Entity(
    tableName = "visit_items",
    foreignKeys = [
        ForeignKey(
            entity = VisitEntity::class,
            parentColumns = ["id"],
            childColumns = ["visit_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["visit_id"]),
        Index(value = ["medicine_id"])
    ]
)
data class VisitItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "visit_id") val visitId: Long,
    @ColumnInfo(name = "item_type") val itemType: String,
    @ColumnInfo(name = "medicine_id") val medicineId: Long? = null,
    @ColumnInfo(name = "service_id") val serviceId: Long? = null,
    @ColumnInfo(name = "item_name_snapshot") val itemNameSnapshot: String,
    @ColumnInfo(name = "qty_units") val qtyUnits: Int,
    @ColumnInfo(name = "unit_label_snapshot") val unitLabelSnapshot: String,
    @ColumnInfo(name = "unit_price_paise") val unitPricePaise: Long,
    @ColumnInfo(name = "line_total_paise") val lineTotalPaise: Long,
    @ColumnInfo(name = "dosage_note") val dosageNote: String? = null,
    @ColumnInfo(name = "batch_allocations_json") val batchAllocationsJson: String? = null,
    @ColumnInfo(name = "returned_qty_units") val returnedQtyUnits: Int = 0
)
