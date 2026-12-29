package com.amed.clinic.data.local.db.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "medicines",
    indices = [
        Index(value = ["name_normalized"]),
        Index(value = ["is_deleted"])
    ]
)
data class MedicineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "name_normalized") val nameNormalized: String,
    @ColumnInfo(name = "generic_name") val genericName: String? = null,
    @ColumnInfo(name = "unit_type") val unitType: String,
    @ColumnInfo(name = "units_per_strip") val unitsPerStrip: Int = 10,
    @ColumnInfo(name = "strip_sell_price_paise") val stripSellPricePaise: Long = 0L,
    @ColumnInfo(name = "unit_sell_price_paise") val unitSellPricePaise: Long = 0L,
    @ColumnInfo(name = "strip_buy_price_paise") val stripBuyPricePaise: Long = 0L,
    @ColumnInfo(name = "low_stock_threshold_units") val lowStockThresholdUnits: Int = 20,
    @ColumnInfo(name = "is_sample") val isSample: Boolean = false,
    @ColumnInfo(name = "is_deleted") val isDeleted: Boolean = false,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)
