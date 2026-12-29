package com.amed.clinic.data.local.db.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "wholesalers",
    indices = [
        Index(value = ["is_deleted"])
    ]
)
data class WholesalerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "phone") val phone: String? = null,
    @ColumnInfo(name = "address_note") val addressNote: String? = null,
    @ColumnInfo(name = "is_deleted") val isDeleted: Boolean = false,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

@Entity(
    tableName = "medicine_batches",
    foreignKeys = [
        ForeignKey(
            entity = MedicineEntity::class,
            parentColumns = ["id"],
            childColumns = ["medicine_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = WholesalerEntity::class,
            parentColumns = ["id"],
            childColumns = ["wholesaler_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["medicine_id", "is_deleted", "expiry_date"]),
        Index(value = ["wholesaler_id"])
    ]
)
data class MedicineBatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "medicine_id") val medicineId: Long,
    @ColumnInfo(name = "batch_number") val batchNumber: String? = null,
    @ColumnInfo(name = "expiry_date") val expiryDate: Long? = null,
    @ColumnInfo(name = "qty_initial_units") val qtyInitialUnits: Int,
    @ColumnInfo(name = "qty_remaining_units") val qtyRemainingUnits: Int,
    @ColumnInfo(name = "buy_price_per_strip_paise") val buyPricePerStripPaise: Long = 0L,
    @ColumnInfo(name = "wholesaler_id") val wholesalerId: Long? = null,
    @ColumnInfo(name = "supplier_bill_photo_path") val supplierBillPhotoPath: String? = null,
    @ColumnInfo(name = "received_at") val receivedAt: Long,
    @ColumnInfo(name = "is_deleted") val isDeleted: Boolean = false,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)
