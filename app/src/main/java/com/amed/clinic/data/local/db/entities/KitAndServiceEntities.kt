package com.amed.clinic.data.local.db.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "quick_services",
    indices = [
        Index(value = ["is_active"]),
        Index(value = ["sort_order"])
    ]
)
data class QuickServiceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "default_amount_paise") val defaultAmountPaise: Long,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "is_active") val isActive: Boolean = true,
    @ColumnInfo(name = "is_deleted") val isDeleted: Boolean = false,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

@Entity(
    tableName = "combo_kits",
    indices = [
        Index(value = ["is_active"])
    ]
)
data class ComboKitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "name_normalized") val nameNormalized: String,
    @ColumnInfo(name = "default_fee_paise") val defaultFeePaise: Long = 0L,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "is_active") val isActive: Boolean = true,
    @ColumnInfo(name = "is_deleted") val isDeleted: Boolean = false,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

@Entity(
    tableName = "combo_kit_items",
    foreignKeys = [
        ForeignKey(
            entity = ComboKitEntity::class,
            parentColumns = ["id"],
            childColumns = ["kit_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["kit_id"]),
        Index(value = ["medicine_id"]),
        Index(value = ["service_id"])
    ]
)
data class ComboKitItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "kit_id") val kitId: Long,
    @ColumnInfo(name = "medicine_id") val medicineId: Long? = null,
    @ColumnInfo(name = "service_id") val serviceId: Long? = null,
    @ColumnInfo(name = "default_qty_units") val defaultQtyUnits: Int = 1,
    @ColumnInfo(name = "dosage_note") val dosageNote: String? = null
)
