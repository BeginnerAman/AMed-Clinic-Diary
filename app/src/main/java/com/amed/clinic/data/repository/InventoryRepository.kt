package com.amed.clinic.data.repository

import android.database.sqlite.SQLiteFullException
import androidx.room.withTransaction
import com.amed.clinic.core.format.DateFormatters
import com.amed.clinic.core.search.FuzzySearchMatcher
import com.amed.clinic.data.local.db.AMedDatabase
import com.amed.clinic.data.local.db.dao.MedicineWithStock
import com.amed.clinic.data.local.db.entities.AuditLogEntity
import com.amed.clinic.data.local.db.entities.ComboKitEntity
import com.amed.clinic.data.local.db.entities.ComboKitItemEntity
import com.amed.clinic.data.local.db.entities.MedicineBatchEntity
import com.amed.clinic.data.local.db.entities.MedicineEntity
import com.amed.clinic.data.local.db.entities.QuickServiceEntity
import com.amed.clinic.data.local.db.entities.StockLedgerEntity
import com.amed.clinic.data.local.db.entities.WholesalerLedgerEntity
import com.amed.clinic.domain.billing.StripUnitCalculator
import com.amed.clinic.domain.model.ActorRoles
import com.amed.clinic.domain.model.AppResult
import com.amed.clinic.domain.model.AuditActions
import com.amed.clinic.domain.model.PaymentModes
import com.amed.clinic.domain.model.StockLedgerReasons
import com.amed.clinic.domain.model.WholesalerEntryTypes
import kotlinx.coroutines.flow.Flow
import java.io.IOException

data class KitItemDraft(
    val medicineId: Long? = null,
    val serviceId: Long? = null,
    val qtyUnits: Int = 1,
    val dosageNote: String? = null
)

class InventoryRepository(private val db: AMedDatabase) {

    fun observeMedicinesWithStock(todayEpochDay: Long): Flow<List<MedicineWithStock>> =
        db.medicineDao().observeAllWithStock(todayEpochDay)

    fun observeBatchesForMedicine(medicineId: Long): Flow<List<MedicineBatchEntity>> =
        db.medicineDao().observeActiveBatchesForMedicine(medicineId)

    fun observeStockPassbook(medicineId: Long): Flow<List<StockLedgerEntity>> =
        db.stockLedgerDao().observeForMedicine(medicineId, limit = 100, offset = 0)

    fun observeQuickServices(): Flow<List<QuickServiceEntity>> =
        db.quickServiceDao().observeAllActive()

    fun observeComboKits(): Flow<List<ComboKitEntity>> =
        db.comboKitDao().observeAllActive()

    suspend fun getComboKitItems(kitId: Long): List<ComboKitItemEntity> =
        db.comboKitDao().getItemsForKit(kitId)

    suspend fun saveMedicine(
        id: Long?,
        name: String,
        genericName: String?,
        unitType: String,
        unitsPerStrip: Int,
        stripSellPricePaise: Long,
        stripBuyPricePaise: Long,
        lowStockThresholdUnits: Int,
        openingStrips: Int = 0,
        actorRole: String = ActorRoles.OWNER
    ): AppResult<Long> {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return AppResult.Error("Dawa ka naam zaroori hai.")
        val safePerStrip = unitsPerStrip.coerceAtLeast(1)
        val safeSell = stripSellPricePaise.coerceAtLeast(0L)
        val safeBuy = stripBuyPricePaise.coerceAtLeast(0L)
        val unitSell = StripUnitCalculator.deriveUnitSellPricePaise(safeSell, safePerStrip)
        val normalized = FuzzySearchMatcher.normalize("$cleanName ${genericName.orEmpty()}")
        val now = System.currentTimeMillis()
        val today = DateFormatters.todayEpochDay()

        return try {
            val savedId = db.withTransaction {
                if (id == null || id == 0L) {
                    val medId = db.medicineDao().insertMedicine(
                        MedicineEntity(
                            name = cleanName,
                            nameNormalized = normalized,
                            genericName = genericName?.trim()?.ifEmpty { null },
                            unitType = unitType,
                            unitsPerStrip = safePerStrip,
                            stripSellPricePaise = safeSell,
                            unitSellPricePaise = unitSell,
                            stripBuyPricePaise = safeBuy,
                            lowStockThresholdUnits = lowStockThresholdUnits.coerceAtLeast(0),
                            isSample = false,
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                    val openingUnits = openingStrips.coerceAtLeast(0) * safePerStrip
                    if (openingUnits > 0) {
                        val batchId = db.medicineDao().insertBatch(
                            MedicineBatchEntity(
                                medicineId = medId,
                                batchNumber = "OPENING",
                                expiryDate = today + 365L,
                                qtyInitialUnits = openingUnits,
                                qtyRemainingUnits = openingUnits,
                                buyPricePerStripPaise = safeBuy,
                                receivedAt = now,
                                createdAt = now,
                                updatedAt = now
                            )
                        )
                        db.stockLedgerDao().insert(
                            StockLedgerEntity(
                                medicineId = medId,
                                batchId = batchId,
                                deltaUnits = openingUnits,
                                balanceAfterUnits = openingUnits,
                                reason = StockLedgerReasons.OPENING,
                                note = "Opening stock",
                                entryTimestamp = now,
                                actorRole = actorRole
                            )
                        )
                    }
                    db.auditLogDao().insert(
                        AuditLogEntity(
                            entityType = "MEDICINE",
                            entityId = medId,
                            action = AuditActions.CREATE,
                            summaryNote = "Added $cleanName",
                            actorRole = actorRole,
                            timestamp = now
                        )
                    )
                    medId
                } else {
                    val existing = db.medicineDao().getById(id)
                        ?: throw IllegalStateException("Dawa nahi mili.")
                    db.medicineDao().updateMedicine(
                        existing.copy(
                            name = cleanName,
                            nameNormalized = normalized,
                            genericName = genericName?.trim()?.ifEmpty { null },
                            unitType = unitType,
                            unitsPerStrip = safePerStrip,
                            stripSellPricePaise = safeSell,
                            unitSellPricePaise = unitSell,
                            stripBuyPricePaise = safeBuy,
                            lowStockThresholdUnits = lowStockThresholdUnits.coerceAtLeast(0),
                            updatedAt = now
                        )
                    )
                    db.auditLogDao().insert(
                        AuditLogEntity(
                            entityType = "MEDICINE",
                            entityId = id,
                            action = AuditActions.UPDATE,
                            summaryNote = "Updated $cleanName",
                            actorRole = actorRole,
                            timestamp = now
                        )
                    )
                    id
                }
            }
            AppResult.Success(savedId)
        } catch (e: SQLiteFullException) {
            AppResult.Error("Phone me jagah kam hai - thodi files hata kar dubara try karein.", e)
        } catch (e: IOException) {
            AppResult.Error("Phone me jagah kam hai - thodi files hata kar dubara try karein.", e)
        } catch (e: Exception) {
            AppResult.Error(e.message ?: "Dawa save nahi ho saki.", e)
        }
    }

    suspend fun addStockBatch(
        medicineId: Long,
        strips: Int,
        looseUnits: Int,
        batchNumber: String?,
        expiryEpochDay: Long?,
        buyPricePerStripPaise: Long,
        wholesalerId: Long? = null,
        billRef: String? = null,
        billPhotoPath: String? = null,
        wholesalerDuePaise: Long = 0L,
        note: String? = null,
        actorRole: String = ActorRoles.OWNER
    ): AppResult<Long> {
        val now = System.currentTimeMillis()
        val today = DateFormatters.todayEpochDay()

        return try {
            val batchId = db.withTransaction {
                val med = db.medicineDao().getById(medicineId)
                    ?: throw IllegalStateException("Dawa nahi mili.")
                val totalUnits = StripUnitCalculator.toTotalUnits(strips, looseUnits, med.unitsPerStrip)
                if (totalUnits <= 0) {
                    throw IllegalArgumentException("Kam se kam 1 unit stock dalein.")
                }

                val bId = db.medicineDao().insertBatch(
                    MedicineBatchEntity(
                        medicineId = medicineId,
                        batchNumber = batchNumber?.trim()?.ifEmpty { null },
                        expiryDate = expiryEpochDay,
                        qtyInitialUnits = totalUnits,
                        qtyRemainingUnits = totalUnits,
                        buyPricePerStripPaise = buyPricePerStripPaise.coerceAtLeast(0L),
                        wholesalerId = wholesalerId,
                        supplierBillPhotoPath = billPhotoPath,
                        receivedAt = now,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                val newBalance = db.medicineDao().getTotalStockUnits(medicineId)
                db.stockLedgerDao().insert(
                    StockLedgerEntity(
                        medicineId = medicineId,
                        batchId = bId,
                        deltaUnits = totalUnits,
                        balanceAfterUnits = newBalance,
                        reason = StockLedgerReasons.PURCHASE,
                        note = note?.trim()?.ifEmpty { null } ?: "Stock inward",
                        entryTimestamp = now,
                        actorRole = actorRole
                    )
                )

                if (wholesalerId != null && wholesalerDuePaise > 0L) {
                    val prevDue = db.wholesalerLedgerDao().getBalanceForWholesaler(wholesalerId)
                    db.wholesalerLedgerDao().insert(
                        WholesalerLedgerEntity(
                            wholesalerId = wholesalerId,
                            deltaPaise = wholesalerDuePaise,
                            balanceAfterPaise = prevDue + wholesalerDuePaise,
                            entryType = WholesalerEntryTypes.PURCHASE_DUE,
                            paymentMode = PaymentModes.UDHAAR,
                            billRef = billRef?.trim()?.ifEmpty { null },
                            billPhotoPath = billPhotoPath,
                            entryDate = today,
                            note = "Stock: ${med.name}",
                            entryTimestamp = now
                        )
                    )
                }

                db.auditLogDao().insert(
                    AuditLogEntity(
                        entityType = "MEDICINE",
                        entityId = medicineId,
                        action = AuditActions.UPDATE,
                        summaryNote = "Added $totalUnits units to ${med.name}",
                        actorRole = actorRole,
                        timestamp = now
                    )
                )
                bId
            }
            AppResult.Success(batchId)
        } catch (e: SQLiteFullException) {
            AppResult.Error("Phone me jagah kam hai - thodi files hata kar dubara try karein.", e)
        } catch (e: IOException) {
            AppResult.Error("Phone me jagah kam hai - thodi files hata kar dubara try karein.", e)
        } catch (e: Exception) {
            AppResult.Error(e.message ?: "Stock add nahi ho saka.", e)
        }
    }

    suspend fun softDeleteMedicine(id: Long, actorRole: String = ActorRoles.OWNER): AppResult<Unit> =
        runCatching {
            val now = System.currentTimeMillis()
            db.withTransaction {
                db.medicineDao().softDelete(id, now)
                db.auditLogDao().insert(
                    AuditLogEntity(
                        entityType = "MEDICINE",
                        entityId = id,
                        action = AuditActions.SOFT_DELETE,
                        summaryNote = "Medicine soft deleted",
                        actorRole = actorRole,
                        timestamp = now
                    )
                )
            }
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Error("Dawa hatane me dikkat aayi.", it) }
        )

    // Quick Services CRUD (never touches stock)
    suspend fun saveQuickService(
        id: Long?,
        name: String,
        defaultAmountPaise: Long,
        actorRole: String = ActorRoles.OWNER
    ): AppResult<Unit> {
        val clean = name.trim()
        if (clean.isEmpty()) return AppResult.Error("Service ka naam dalein.")
        val now = System.currentTimeMillis()
        return runCatching {
            db.withTransaction {
                if (id == null || id == 0L) {
                    val newId = db.quickServiceDao().insert(
                        QuickServiceEntity(
                            name = clean,
                            defaultAmountPaise = defaultAmountPaise.coerceAtLeast(0L),
                            sortOrder = 10,
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                    db.auditLogDao().insert(
                        AuditLogEntity(
                            entityType = "SERVICE",
                            entityId = newId,
                            action = AuditActions.CREATE,
                            summaryNote = "Added $clean",
                            actorRole = actorRole,
                            timestamp = now
                        )
                    )
                } else {
                    val existing = db.quickServiceDao().getById(id) ?: throw IllegalStateException("Service nahi mili.")
                    db.quickServiceDao().update(
                        existing.copy(
                            name = clean,
                            defaultAmountPaise = defaultAmountPaise.coerceAtLeast(0L),
                            updatedAt = now
                        )
                    )
                    db.auditLogDao().insert(
                        AuditLogEntity(
                            entityType = "SERVICE",
                            entityId = id,
                            action = AuditActions.UPDATE,
                            summaryNote = "Updated $clean",
                            actorRole = actorRole,
                            timestamp = now
                        )
                    )
                }
            }
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Error(it.message ?: "Service save nahi ho saki.", it) }
        )
    }

    suspend fun softDeleteQuickService(id: Long): AppResult<Unit> = runCatching {
        db.quickServiceDao().softDelete(id, System.currentTimeMillis())
    }.fold(
        onSuccess = { AppResult.Success(Unit) },
        onFailure = { AppResult.Error("Service hatane me dikkat aayi.", it) }
    )

    // Combo Kits CRUD
    suspend fun saveComboKit(
        id: Long?,
        name: String,
        items: List<KitItemDraft>,
        actorRole: String = ActorRoles.OWNER
    ): AppResult<Unit> {
        val clean = name.trim()
        if (clean.isEmpty()) return AppResult.Error("Kit ka naam dalein.")
        if (items.isEmpty()) return AppResult.Error("Kam se kam 1 dawa ya service chunein.")
        val now = System.currentTimeMillis()
        val normalized = FuzzySearchMatcher.normalize(clean)

        return runCatching {
            db.withTransaction {
                val kitId = if (id == null || id == 0L) {
                    db.comboKitDao().insertKit(
                        ComboKitEntity(
                            name = clean,
                            nameNormalized = normalized,
                            sortOrder = 10,
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                } else {
                    db.comboKitDao().updateKit(
                        ComboKitEntity(
                            id = id,
                            name = clean,
                            nameNormalized = normalized,
                            sortOrder = 10,
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                    db.comboKitDao().clearItemsForKit(id)
                    id
                }
                db.comboKitDao().insertItems(
                    items.map {
                        ComboKitItemEntity(
                            kitId = kitId,
                            medicineId = it.medicineId,
                            serviceId = it.serviceId,
                            defaultQtyUnits = it.qtyUnits.coerceAtLeast(1),
                            dosageNote = it.dosageNote?.trim()?.ifEmpty { null }
                        )
                    }
                )
                db.auditLogDao().insert(
                    AuditLogEntity(
                        entityType = "KIT",
                        entityId = kitId,
                        action = if (id == null) AuditActions.CREATE else AuditActions.UPDATE,
                        summaryNote = "Saved kit $clean",
                        actorRole = actorRole,
                        timestamp = now
                    )
                )
            }
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Error(it.message ?: "Kit save nahi ho saka.", it) }
        )
    }

    suspend fun softDeleteComboKit(id: Long): AppResult<Unit> = runCatching {
        db.comboKitDao().softDelete(id, System.currentTimeMillis())
    }.fold(
        onSuccess = { AppResult.Success(Unit) },
        onFailure = { AppResult.Error("Kit hatane me dikkat aayi.", it) }
    )
}
