package com.amed.clinic.data.repository

import android.database.sqlite.SQLiteFullException
import androidx.room.withTransaction
import com.amed.clinic.core.format.CurrencyFormatter
import com.amed.clinic.core.format.DateFormatters
import com.amed.clinic.core.search.FuzzySearchMatcher
import com.amed.clinic.data.local.db.AMedDatabase
import com.amed.clinic.data.local.db.dao.MedicineWithStock
import com.amed.clinic.data.local.db.dao.PatientWithBalance
import com.amed.clinic.data.local.db.dao.PeriodTotals
import com.amed.clinic.data.local.db.dao.VisitWithPatient
import com.amed.clinic.data.local.db.entities.AuditLogEntity
import com.amed.clinic.data.local.db.entities.ComboKitEntity
import com.amed.clinic.data.local.db.entities.ComboKitItemEntity
import com.amed.clinic.data.local.db.entities.DraftEntryEntity
import com.amed.clinic.data.local.db.entities.PatientEntity
import com.amed.clinic.data.local.db.entities.QuickServiceEntity
import com.amed.clinic.data.local.db.entities.StockLedgerEntity
import com.amed.clinic.data.local.db.entities.UdhaarLedgerEntity
import com.amed.clinic.data.local.db.entities.VisitEntity
import com.amed.clinic.data.local.db.entities.VisitItemEntity
import com.amed.clinic.domain.billing.FifoAllocator
import com.amed.clinic.domain.billing.FifoBatchSnapshot
import com.amed.clinic.domain.billing.PaymentValidationResult
import com.amed.clinic.domain.billing.SplitPaymentValidator
import com.amed.clinic.domain.billing.StripUnitCalculator
import com.amed.clinic.domain.model.ActorRoles
import com.amed.clinic.domain.model.AppResult
import com.amed.clinic.domain.model.AuditActions
import com.amed.clinic.domain.model.BatchAllocation
import com.amed.clinic.domain.model.PaymentModes
import com.amed.clinic.domain.model.StockLedgerReasons
import com.amed.clinic.domain.model.UdhaarEntryTypes
import com.amed.clinic.domain.model.UnitTypes
import com.amed.clinic.domain.model.VisitEntryTypes
import com.amed.clinic.domain.model.VisitItemTypes
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException

@Serializable
data class DraftBillItem(
    val key: String,
    val itemType: String, // MEDICINE or SERVICE
    val medicineId: Long? = null,
    val serviceId: Long? = null,
    val name: String,
    val qtyUnits: Int,
    val unitLabel: String,
    val unitPricePaise: Long,
    val dosageNote: String? = null
)

@Serializable
data class VisitDraftPayload(
    val selectedPatientId: Long? = null,
    val patientName: String = "",
    val patientPhone: String = "",
    val guardianName: String = "",
    val villageArea: String = "",
    val ageText: String = "",
    val complaintNote: String = "",
    val items: List<DraftBillItem> = emptyList(),
    val manualTotalOverridePaise: Long? = null,
    val discountPaise: Long = 0L,
    val paymentMode: String = PaymentModes.CASH,
    val visitDateEpochDay: Long? = null,
    val isSplitMode: Boolean = false,
    val splitCashPaise: Long = 0L,
    val splitUpiPaise: Long = 0L,
    val splitUdhaarPaise: Long = 0L,
    val billPhotoPath: String? = null
)

data class SaveVisitResult(
    val visitId: Long,
    val patientId: Long,
    val patientName: String,
    val patientPhone: String?,
    val netAmountPaise: Long,
    val paymentMode: String,
    val usedExpiredWarning: Boolean,
    val usedZeroStockWarning: Boolean,
    val parchiText: String,
    val createdNewPatient: Boolean = false
)

data class ReturnItemSelection(
    val visitItemId: Long,
    val returnQtyUnits: Int
)

data class ReturnResult(
    val returnVisitId: Long,
    val refundPaise: Long
)

data class KitPreloadData(
    val kit: ComboKitEntity,
    val items: List<DraftBillItem>
)

class VisitRepository(private val db: AMedDatabase) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun observeVisitsForDate(epochDay: Long): Flow<List<VisitWithPatient>> =
        db.visitDao().observeVisitsForDate(epochDay)

    fun observePeriodTotals(startEpochDay: Long, endEpochDay: Long): Flow<PeriodTotals> =
        db.visitDao().observePeriodTotals(startEpochDay, endEpochDay)

    fun observePatientsWithBalance(): Flow<List<PatientWithBalance>> =
        db.patientDao().observeAllWithBalance()

    fun observeMedicinesWithStock(todayEpochDay: Long): Flow<List<MedicineWithStock>> =
        db.medicineDao().observeAllWithStock(todayEpochDay)

    fun observeQuickServices(): Flow<List<QuickServiceEntity>> =
        db.quickServiceDao().observeAllActive()

    fun observeComboKits(): Flow<List<ComboKitEntity>> =
        db.comboKitDao().observeAllActive()

    fun observeNonSampleVisitCount(): Flow<Int> =
        db.visitDao().observeNonSampleActiveCount()

    suspend fun getVisitItems(visitId: Long): List<VisitItemEntity> =
        db.visitDao().getItemsForVisit(visitId)

    /**
     * Records medicine return / exchange atomically:
     * - Validates max returnable qty (`qty_units - returned_qty_units`).
     * - Restores returned units back into original batches (reverse FIFO) + appends immutable RETURN stock_ledger row.
     * - Creates a child RETURN visit row with negative amounts so period reports net out accurately.
     * - Appends RETURN_CREDIT to udhaar_ledger when adjusted against due.
     */
    suspend fun recordMedicineReturn(
        originalVisitId: Long,
        selections: List<ReturnItemSelection>,
        refundMode: String, // CASH, UPI, or UDHAAR
        note: String?,
        actorRole: String = ActorRoles.OWNER
    ): AppResult<ReturnResult> {
        val cleanSelections = selections.filter { it.returnQtyUnits > 0 }
        if (cleanSelections.isEmpty()) {
            return AppResult.Error("Select at least 1 item to return.")
        }
        val now = System.currentTimeMillis()
        val today = DateFormatters.todayEpochDay()

        return try {
            val result = db.withTransaction {
                val original = db.visitDao().getVisitById(originalVisitId)
                    ?: throw IllegalStateException("Original bill not found.")
                if (original.entryType != VisitEntryTypes.VISIT) {
                    throw IllegalStateException("Cannot return items from a return entry.")
                }

                val existingItems = db.visitDao().getItemsForVisit(originalVisitId).associateBy { it.id }
                var totalRefundPaise = 0L
                val returnVisitItems = mutableListOf<VisitItemEntity>()

                for (sel in cleanSelections) {
                    val item = existingItems[sel.visitItemId]
                        ?: throw IllegalStateException("Bill item not found.")
                    val maxReturnable = (item.qtyUnits - item.returnedQtyUnits).coerceAtLeast(0)
                    if (sel.returnQtyUnits > maxReturnable) {
                        throw IllegalArgumentException("${item.itemNameSnapshot}: max $maxReturnable ${item.unitLabelSnapshot} returnable.")
                    }

                    val lineRefund = StripUnitCalculator.calculateLineTotalPaise(item.unitPricePaise, sel.returnQtyUnits)
                    totalRefundPaise += lineRefund
                    db.visitDao().incrementReturnedQty(item.id, sel.returnQtyUnits)

                    if (item.itemType == VisitItemTypes.MEDICINE && item.medicineId != null) {
                        val originalAllocs: List<BatchAllocation> = item.batchAllocationsJson?.let { raw ->
                            runCatching { json.decodeFromString<List<BatchAllocation>>(raw) }.getOrNull()
                        }.orEmpty()
                        val restorePlan = FifoAllocator.planReturnRestore(originalAllocs, sel.returnQtyUnits)
                        var runningBal = db.medicineDao().getTotalStockUnits(item.medicineId)
                        for (alloc in restorePlan) {
                            if (alloc.batchId != null) {
                                db.medicineDao().adjustBatchQty(alloc.batchId, alloc.qtyUnits, now)
                            }
                            runningBal += alloc.qtyUnits
                            db.stockLedgerDao().insert(
                                StockLedgerEntity(
                                    medicineId = item.medicineId,
                                    batchId = alloc.batchId,
                                    deltaUnits = alloc.qtyUnits,
                                    balanceAfterUnits = runningBal,
                                    reason = StockLedgerReasons.RETURN,
                                    refVisitId = originalVisitId,
                                    note = note?.trim()?.ifEmpty { null } ?: "Return (Bill #$originalVisitId)",
                                    entryTimestamp = now,
                                    actorRole = actorRole
                                )
                            )
                        }
                    }

                    returnVisitItems.add(
                        VisitItemEntity(
                            visitId = 0L, // replaced after insert
                            itemType = item.itemType,
                            medicineId = item.medicineId,
                            serviceId = item.serviceId,
                            itemNameSnapshot = item.itemNameSnapshot,
                            qtyUnits = sel.returnQtyUnits,
                            unitLabelSnapshot = item.unitLabelSnapshot,
                            unitPricePaise = item.unitPricePaise,
                            lineTotalPaise = -lineRefund,
                            dosageNote = "Return"
                        )
                    )
                }

                val refundCash = if (refundMode == PaymentModes.CASH) -totalRefundPaise else 0L
                val refundUpi = if (refundMode == PaymentModes.UPI) -totalRefundPaise else 0L
                val refundUdhaar = if (refundMode == PaymentModes.UDHAAR) -totalRefundPaise else 0L

                val retVisitId = db.visitDao().insertVisit(
                    VisitEntity(
                        patientId = original.patientId,
                        visitDate = today,
                        visitTimestamp = now,
                        complaintNote = "Return (Bill #$originalVisitId)" + (note?.trim()?.takeIf { it.isNotEmpty() }?.let { " - $it" }.orEmpty()),
                        totalAmountPaise = -totalRefundPaise,
                        discountPaise = 0L,
                        netAmountPaise = -totalRefundPaise,
                        paidCashPaise = refundCash,
                        paidUpiPaise = refundUpi,
                        udhaarPaise = refundUdhaar,
                        isFree = false,
                        paymentSummaryMode = refundMode,
                        entryType = VisitEntryTypes.RETURN,
                        parentVisitId = originalVisitId,
                        isSample = false,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                db.visitDao().insertItems(returnVisitItems.map { it.copy(visitId = retVisitId) })

                if (refundMode == PaymentModes.UDHAAR && totalRefundPaise > 0L) {
                    val prevBal = db.udhaarLedgerDao().getBalanceForPatient(original.patientId)
                    db.udhaarLedgerDao().insert(
                        UdhaarLedgerEntity(
                            patientId = original.patientId,
                            visitId = retVisitId,
                            deltaPaise = -totalRefundPaise,
                            balanceAfterPaise = prevBal - totalRefundPaise,
                            entryType = UdhaarEntryTypes.RETURN_CREDIT,
                            paymentMode = PaymentModes.ADJUST,
                            entryDate = today,
                            note = "Medicine return (Bill #$originalVisitId)",
                            isSample = false,
                            entryTimestamp = now,
                            actorRole = actorRole
                        )
                    )
                }

                db.auditLogDao().insert(
                    AuditLogEntity(
                        entityType = "VISIT",
                        entityId = retVisitId,
                        action = AuditActions.RETURN,
                        summaryNote = "Return against #$originalVisitId - ${CurrencyFormatter.formatPaise(totalRefundPaise)} ($refundMode)",
                        actorRole = actorRole,
                        timestamp = now
                    )
                )

                ReturnResult(returnVisitId = retVisitId, refundPaise = totalRefundPaise)
            }
            AppResult.Success(result)
        } catch (e: SQLiteFullException) {
            AppResult.Error("Storage full. Free up space and try again.", e)
        } catch (e: Exception) {
            AppResult.Error(e.message ?: "Unable to save return.", e)
        }
    }

    suspend fun loadKitPreload(kit: ComboKitEntity): KitPreloadData {
        val rawItems: List<ComboKitItemEntity> = db.comboKitDao().getItemsForKit(kit.id)
        val built = mutableListOf<DraftBillItem>()
        for (row in rawItems) {
            when {
                row.medicineId != null -> {
                    val med = db.medicineDao().getById(row.medicineId) ?: continue
                    built.add(
                        DraftBillItem(
                            key = "med_${med.id}",
                            itemType = VisitItemTypes.MEDICINE,
                            medicineId = med.id,
                            name = med.name,
                            qtyUnits = row.defaultQtyUnits.coerceAtLeast(1),
                            unitLabel = UnitTypes.singularLabel(med.unitType),
                            unitPricePaise = med.unitSellPricePaise,
                            dosageNote = row.dosageNote
                        )
                    )
                }
                row.serviceId != null -> {
                    val svc = db.quickServiceDao().getById(row.serviceId) ?: continue
                    built.add(
                        DraftBillItem(
                            key = "svc_${svc.id}",
                            itemType = VisitItemTypes.SERVICE,
                            serviceId = svc.id,
                            name = svc.name,
                            qtyUnits = row.defaultQtyUnits.coerceAtLeast(1),
                            unitLabel = "service",
                            unitPricePaise = svc.defaultAmountPaise,
                            dosageNote = row.dosageNote
                        )
                    )
                }
            }
        }
        return KitPreloadData(kit = kit, items = built)
    }

    suspend fun saveVisit(
        draft: VisitDraftPayload,
        clinicName: String,
        doctorName: String,
        actorRole: String = ActorRoles.OWNER
    ): AppResult<SaveVisitResult> {
        val cleanName = draft.patientName.trim()
        if (draft.selectedPatientId == null && cleanName.isEmpty()) {
            return AppResult.Error("Enter patient name.")
        }

        val itemsTotal = draft.items.sumOf {
            StripUnitCalculator.calculateLineTotalPaise(it.unitPricePaise, it.qtyUnits)
        }
        val effectiveTotal = draft.manualTotalOverridePaise ?: itemsTotal

        val validation = if (draft.isSplitMode) {
            SplitPaymentValidator.validateSplit(
                totalAmountPaise = effectiveTotal,
                discountPaise = draft.discountPaise,
                cashPaise = draft.splitCashPaise,
                upiPaise = draft.splitUpiPaise,
                udhaarPaise = draft.splitUdhaarPaise
            )
        } else {
            SplitPaymentValidator.validateSingleMode(
                totalAmountPaise = effectiveTotal,
                discountPaise = draft.discountPaise,
                mode = draft.paymentMode
            )
        }

        val breakdown = when (validation) {
            is PaymentValidationResult.Invalid -> return AppResult.Error(validation.message)
            is PaymentValidationResult.Valid -> validation.breakdown
        }

        val now = System.currentTimeMillis()
        val visitDate = draft.visitDateEpochDay ?: DateFormatters.todayEpochDay()
        val today = DateFormatters.todayEpochDay()

        return try {
            var anyExpired = false
            var anyZeroStock = false
            var createdNewPatient = false

            val result = db.withTransaction {
                // 1. Resolve or create patient (phone is never unique-locked)
                val patient = if (draft.selectedPatientId != null) {
                    db.patientDao().getById(draft.selectedPatientId)?.also { existing ->
                        db.patientDao().update(existing.copy(updatedAt = now))
                    } ?: throw IllegalStateException("Selected patient not found.")
                } else {
                    val ageInt = draft.ageText.trim().toIntOrNull()?.takeIf { it in 0..130 }
                    val newPatient = PatientEntity(
                        name = cleanName,
                        nameNormalized = FuzzySearchMatcher.normalize(
                            listOf(cleanName, draft.guardianName, draft.villageArea, draft.patientPhone)
                                .joinToString(" ")
                        ),
                        phone = draft.patientPhone.trim().ifEmpty { null },
                        guardianName = draft.guardianName.trim().ifEmpty { null },
                        villageArea = draft.villageArea.trim().ifEmpty { null },
                        age = ageInt,
                        isSample = false,
                        createdAt = now,
                        updatedAt = now
                    )
                    val newId = db.patientDao().insert(newPatient)
                    createdNewPatient = true
                    newPatient.copy(id = newId)
                }

                // 2. Insert visit header
                val complaintSummary = draft.complaintNote.trim().ifEmpty {
                    draft.items.take(3).joinToString(", ") { it.name }.ifEmpty { "OPD Visit" }
                }
                val visitId = db.visitDao().insertVisit(
                    VisitEntity(
                        patientId = patient.id,
                        visitDate = visitDate,
                        visitTimestamp = now,
                        complaintNote = complaintSummary,
                        totalAmountPaise = breakdown.totalAmountPaise,
                        discountPaise = breakdown.discountPaise,
                        netAmountPaise = breakdown.netAmountPaise,
                        paidCashPaise = breakdown.paidCashPaise,
                        paidUpiPaise = breakdown.paidUpiPaise,
                        udhaarPaise = breakdown.udhaarPaise,
                        isFree = breakdown.isFree,
                        paymentSummaryMode = breakdown.summaryMode,
                        entryType = VisitEntryTypes.VISIT,
                        billPhotoPath = draft.billPhotoPath,
                        isSample = false,
                        createdAt = now,
                        updatedAt = now
                    )
                )

                // 3. Insert visit items + Silent FIFO stock deduction (medicines only)
                val entities = mutableListOf<VisitItemEntity>()
                for (item in draft.items) {
                    val lineTotal = StripUnitCalculator.calculateLineTotalPaise(item.unitPricePaise, item.qtyUnits)
                    var allocJson: String? = null

                    if (item.itemType == VisitItemTypes.MEDICINE && item.medicineId != null) {
                        val batches = db.medicineDao().getActiveBatchesForMedicine(item.medicineId)
                        val snapshots = batches.map {
                            FifoBatchSnapshot(
                                id = it.id,
                                expiryEpochDay = it.expiryDate,
                                qtyRemainingUnits = it.qtyRemainingUnits,
                                receivedAt = it.receivedAt
                            )
                        }
                        val fifo = FifoAllocator.allocate(
                            batches = snapshots,
                            requestedQtyUnits = item.qtyUnits,
                            todayEpochDay = today
                        )
                        if (fifo.usedExpiredBatch) anyExpired = true
                        if (fifo.hadZeroStockShortage) anyZeroStock = true

                        var runningBalance = db.medicineDao().getTotalStockUnits(item.medicineId)
                        for (alloc in fifo.allocations) {
                            if (alloc.batchId != null) {
                                db.medicineDao().adjustBatchQty(alloc.batchId, -alloc.qtyUnits, now)
                            }
                            runningBalance -= alloc.qtyUnits
                            db.stockLedgerDao().insert(
                                StockLedgerEntity(
                                    medicineId = item.medicineId,
                                    batchId = alloc.batchId,
                                    deltaUnits = -alloc.qtyUnits,
                                    balanceAfterUnits = runningBalance,
                                    reason = StockLedgerReasons.SALE,
                                    refVisitId = visitId,
                                    note = when {
                                        alloc.wasExpired -> "Expired batch used"
                                        alloc.wasUnbatchedShortage -> "Zero-stock sale"
                                        else -> "Bill #$visitId"
                                    },
                                    entryTimestamp = now,
                                    actorRole = actorRole
                                )
                            )
                        }
                        allocJson = json.encodeToString(fifo.allocations)
                    }

                    entities.add(
                        VisitItemEntity(
                            visitId = visitId,
                            itemType = item.itemType,
                            medicineId = item.medicineId,
                            serviceId = item.serviceId,
                            itemNameSnapshot = item.name,
                            qtyUnits = item.qtyUnits,
                            unitLabelSnapshot = item.unitLabel,
                            unitPricePaise = item.unitPricePaise,
                            lineTotalPaise = lineTotal,
                            dosageNote = item.dosageNote,
                            batchAllocationsJson = allocJson
                        )
                    )
                }
                if (entities.isNotEmpty()) {
                    db.visitDao().insertItems(entities)
                }

                // 4. Append immutable Udhaar ledger entry if due > 0
                if (breakdown.udhaarPaise > 0L) {
                    val prevBalance = db.udhaarLedgerDao().getBalanceForPatient(patient.id)
                    db.udhaarLedgerDao().insert(
                        UdhaarLedgerEntity(
                            patientId = patient.id,
                            visitId = visitId,
                            deltaPaise = breakdown.udhaarPaise,
                            balanceAfterPaise = prevBalance + breakdown.udhaarPaise,
                            entryType = UdhaarEntryTypes.BILL_DUE,
                            paymentMode = PaymentModes.UDHAAR,
                            entryDate = visitDate,
                            note = "Bill #$visitId",
                            isSample = false,
                            entryTimestamp = now,
                            actorRole = actorRole
                        )
                    )
                }

                // 5. Audit & clear active draft
                db.auditLogDao().insert(
                    AuditLogEntity(
                        entityType = "VISIT",
                        entityId = visitId,
                        action = AuditActions.CREATE,
                        summaryNote = "${patient.name} - ${CurrencyFormatter.formatPaise(breakdown.netAmountPaise)} (${breakdown.summaryMode})",
                        actorRole = actorRole,
                        timestamp = now
                    )
                )
                db.draftDao().deleteById(DraftEntryEntity.ACTIVE_VISIT_DRAFT_ID)

                SaveVisitResult(
                    visitId = visitId,
                    patientId = patient.id,
                    patientName = patient.name,
                    patientPhone = patient.phone,
                    netAmountPaise = breakdown.netAmountPaise,
                    paymentMode = breakdown.summaryMode,
                    usedExpiredWarning = anyExpired,
                    usedZeroStockWarning = anyZeroStock,
                    parchiText = buildParchiText(
                        clinicName = clinicName,
                        doctorName = doctorName,
                        patientName = patient.name,
                        visitDate = visitDate,
                        items = draft.items,
                        totalPaise = breakdown.totalAmountPaise,
                        discountPaise = breakdown.discountPaise,
                        netPaise = breakdown.netAmountPaise,
                        paidCashPaise = breakdown.paidCashPaise,
                        paidUpiPaise = breakdown.paidUpiPaise,
                        udhaarPaise = breakdown.udhaarPaise,
                        isFree = breakdown.isFree
                    ),
                    createdNewPatient = createdNewPatient
                )
            }
            AppResult.Success(result)
        } catch (e: SQLiteFullException) {
            AppResult.Error("Storage full. Free up space and try again.", e)
        } catch (e: IOException) {
            AppResult.Error("Storage full. Free up space and try again.", e)
        } catch (e: Exception) {
            AppResult.Error(e.message ?: "Unable to save bill.", e)
        }
    }

    /**
     * Soft-deletes a visit and appends reversing immutable entries to stock_ledger & udhaar_ledger.
     * Used by the 5-10s Undo snackbar and owner delete action.
     */
    suspend fun undoOrSoftDeleteVisit(
        visitId: Long,
        actorRole: String = ActorRoles.OWNER,
        reasonNote: String = "Undo save",
        removePatientIfOrphan: Boolean = false
    ): AppResult<Unit> = runCatching {
        val now = System.currentTimeMillis()
        db.withTransaction {
            val visit = db.visitDao().getVisitById(visitId) ?: return@withTransaction
            if (visit.isDeleted) return@withTransaction

            db.visitDao().softDelete(visitId, now)

            val items = db.visitDao().getItemsForVisit(visitId)
            for (item in items) {
                if (item.itemType == VisitItemTypes.MEDICINE && item.medicineId != null) {
                    val allocs: List<BatchAllocation> = item.batchAllocationsJson?.let { raw ->
                        runCatching { json.decodeFromString<List<BatchAllocation>>(raw) }.getOrNull()
                    }.orEmpty()
                    var runningBalance = db.medicineDao().getTotalStockUnits(item.medicineId)
                    for (alloc in allocs) {
                        if (alloc.batchId != null) {
                            db.medicineDao().adjustBatchQty(alloc.batchId, alloc.qtyUnits, now)
                        }
                        runningBalance += alloc.qtyUnits
                        db.stockLedgerDao().insert(
                            StockLedgerEntity(
                                medicineId = item.medicineId,
                                batchId = alloc.batchId,
                                deltaUnits = alloc.qtyUnits,
                                balanceAfterUnits = runningBalance,
                                reason = StockLedgerReasons.UNDO_REVERT,
                                refVisitId = visitId,
                                note = reasonNote,
                                entryTimestamp = now,
                                actorRole = actorRole
                            )
                        )
                    }
                }
            }

            if (visit.udhaarPaise > 0L) {
                val prevBalance = db.udhaarLedgerDao().getBalanceForPatient(visit.patientId)
                db.udhaarLedgerDao().insert(
                    UdhaarLedgerEntity(
                        patientId = visit.patientId,
                        visitId = visitId,
                        deltaPaise = -visit.udhaarPaise,
                        balanceAfterPaise = prevBalance - visit.udhaarPaise,
                        entryType = UdhaarEntryTypes.ADJUSTMENT,
                        paymentMode = PaymentModes.ADJUST,
                        entryDate = DateFormatters.todayEpochDay(),
                        note = "$reasonNote (Bill #$visitId)",
                        isSample = visit.isSample,
                        entryTimestamp = now,
                        actorRole = actorRole
                    )
                )
            }

            db.auditLogDao().insert(
                AuditLogEntity(
                    entityType = "VISIT",
                    entityId = visitId,
                    action = AuditActions.SOFT_DELETE,
                    summaryNote = reasonNote,
                    actorRole = actorRole,
                    timestamp = now
                )
            )

            if (removePatientIfOrphan) {
                val hasOtherVisit = db.visitDao().getLatestVisitForPatient(visit.patientId) != null
                val balance = db.udhaarLedgerDao().getBalanceForPatient(visit.patientId)
                if (!hasOtherVisit && balance == 0L) {
                    db.patientDao().softDelete(visit.patientId, now)
                }
            }
        }
    }.fold(
        onSuccess = { AppResult.Success(Unit) },
        onFailure = { AppResult.Error("Unable to undo visit.", it) }
    )

    suspend fun saveDraft(draft: VisitDraftPayload) {
        val hasContent = draft.selectedPatientId != null ||
            draft.patientName.isNotBlank() ||
            draft.patientPhone.isNotBlank() ||
            draft.complaintNote.isNotBlank() ||
            draft.items.isNotEmpty() ||
            draft.manualTotalOverridePaise != null ||
            draft.discountPaise > 0L ||
            draft.isSplitMode ||
            draft.visitDateEpochDay != null ||
            !draft.billPhotoPath.isNullOrBlank()
        runCatching {
            if (hasContent) {
                db.draftDao().upsert(
                    DraftEntryEntity(
                        id = DraftEntryEntity.ACTIVE_VISIT_DRAFT_ID,
                        payloadJson = json.encodeToString(draft),
                        updatedAt = System.currentTimeMillis()
                    )
                )
            } else {
                db.draftDao().deleteById(DraftEntryEntity.ACTIVE_VISIT_DRAFT_ID)
            }
        }
    }

    suspend fun loadDraft(): VisitDraftPayload? {
        return runCatching {
            val row = db.draftDao().getById(DraftEntryEntity.ACTIVE_VISIT_DRAFT_ID) ?: return@runCatching null
            json.decodeFromString<VisitDraftPayload>(row.payloadJson)
        }.getOrNull()
    }

    suspend fun clearDraft() {
        runCatching { db.draftDao().deleteById(DraftEntryEntity.ACTIVE_VISIT_DRAFT_ID) }
    }

    suspend fun buildParchiTextForVisit(
        visitId: Long,
        patientName: String,
        clinicName: String,
        doctorName: String
    ): String {
        val visit = db.visitDao().getVisitById(visitId) ?: return ""
        val items = db.visitDao().getItemsForVisit(visitId).map {
            DraftBillItem(
                key = "i_${it.id}",
                itemType = it.itemType,
                medicineId = it.medicineId,
                serviceId = it.serviceId,
                name = it.itemNameSnapshot,
                qtyUnits = it.qtyUnits,
                unitLabel = it.unitLabelSnapshot,
                unitPricePaise = it.unitPricePaise,
                dosageNote = it.dosageNote
            )
        }
        return buildParchiText(
            clinicName = clinicName,
            doctorName = doctorName,
            patientName = patientName,
            visitDate = visit.visitDate,
            items = items,
            totalPaise = visit.totalAmountPaise,
            discountPaise = visit.discountPaise,
            netPaise = visit.netAmountPaise,
            paidCashPaise = visit.paidCashPaise,
            paidUpiPaise = visit.paidUpiPaise,
            udhaarPaise = visit.udhaarPaise,
            isFree = visit.isFree
        )
    }

    fun buildParchiText(
        clinicName: String,
        doctorName: String,
        patientName: String,
        visitDate: Long,
        items: List<DraftBillItem>,
        totalPaise: Long,
        discountPaise: Long,
        netPaise: Long,
        paidCashPaise: Long,
        paidUpiPaise: Long,
        udhaarPaise: Long,
        isFree: Boolean
    ): String = buildString {
        appendLine("AMed - Clinic Diary")
        if (clinicName.isNotBlank()) appendLine(clinicName)
        if (doctorName.isNotBlank()) appendLine("Dr. $doctorName")
        appendLine("------------------------")
        appendLine("Patient: $patientName")
        appendLine("Date: ${DateFormatters.formatEpochDay(visitDate)}")
        if (items.isNotEmpty()) {
            appendLine("------------------------")
            for (item in items) {
                val dose = if (!item.dosageNote.isNullOrBlank()) " (${item.dosageNote})" else ""
                appendLine("- ${item.name} x${item.qtyUnits} ${item.unitLabel}$dose")
            }
        }
        appendLine("------------------------")
        if (isFree) {
            appendLine("Bill: Free")
        } else {
            val itemsSubtotal = items.sumOf { StripUnitCalculator.calculateLineTotalPaise(it.unitPricePaise, it.qtyUnits) }
            if (items.isNotEmpty() && itemsSubtotal != totalPaise) {
                val diff = totalPaise - itemsSubtotal
                appendLine("Items Subtotal: ${CurrencyFormatter.formatPaise(itemsSubtotal)}")
                val label = if (diff > 0L) "Fee / Other" else "Adjustment"
                appendLine("$label: ${CurrencyFormatter.formatPaise(diff)}")
            }
            if (discountPaise > 0L) {
                appendLine("Total: ${CurrencyFormatter.formatPaise(totalPaise)}")
                appendLine("Discount: -${CurrencyFormatter.formatPaise(discountPaise)}")
            }
            appendLine("Net Bill: ${CurrencyFormatter.formatPaise(netPaise)}")
            if (paidCashPaise > 0L) appendLine("Cash: ${CurrencyFormatter.formatPaise(paidCashPaise)}")
            if (paidUpiPaise > 0L) appendLine("UPI: ${CurrencyFormatter.formatPaise(paidUpiPaise)}")
            if (udhaarPaise > 0L) appendLine("Balance Due: ${CurrencyFormatter.formatPaise(udhaarPaise)}")
        }
    }.trimEnd()
}
