package com.amed.clinic.data.repository

import androidx.room.withTransaction
import com.amed.clinic.core.format.CurrencyFormatter
import com.amed.clinic.core.format.DateFormatters
import com.amed.clinic.data.local.db.AMedDatabase
import com.amed.clinic.data.local.db.dao.PeriodTotals
import com.amed.clinic.data.local.db.entities.AuditLogEntity
import com.amed.clinic.data.local.db.entities.ClinicExpenseEntity
import com.amed.clinic.data.local.db.entities.WholesalerEntity
import com.amed.clinic.data.local.db.entities.WholesalerLedgerEntity
import com.amed.clinic.domain.model.ActorRoles
import com.amed.clinic.domain.model.AppResult
import com.amed.clinic.domain.model.AuditActions
import com.amed.clinic.domain.model.PaymentModes
import com.amed.clinic.domain.model.WholesalerEntryTypes
import kotlinx.coroutines.flow.Flow

class AccountRepository(private val db: AMedDatabase) {

    // Period reports
    fun observePeriodTotals(startEpochDay: Long, endEpochDay: Long): Flow<PeriodTotals> =
        db.visitDao().observePeriodTotals(startEpochDay, endEpochDay)

    fun observeRepaymentsForPeriod(startEpochDay: Long, endEpochDay: Long): Flow<Long> =
        db.udhaarLedgerDao().observeRepaymentsForPeriod(startEpochDay, endEpochDay)

    fun observeTotalPatientUdhaar(): Flow<Long> =
        db.udhaarLedgerDao().observeTotalOutstanding()

    // Clinic Expenses (Layer 3)
    fun observeExpensesForPeriod(startEpochDay: Long, endEpochDay: Long): Flow<List<ClinicExpenseEntity>> =
        db.clinicExpenseDao().observeForPeriod(startEpochDay, endEpochDay)

    fun observeExpenseTotalForPeriod(startEpochDay: Long, endEpochDay: Long): Flow<Long> =
        db.clinicExpenseDao().observeTotalForPeriod(startEpochDay, endEpochDay)

    suspend fun addExpense(
        category: String,
        description: String,
        amountPaise: Long,
        paymentMode: String,
        expenseDateEpochDay: Long = DateFormatters.todayEpochDay(),
        actorRole: String = ActorRoles.OWNER
    ): AppResult<Long> {
        if (amountPaise <= 0L) return AppResult.Error("Sahi kharcha amount dalein.")
        val cleanDesc = description.trim().ifEmpty { category }
        val now = System.currentTimeMillis()
        return runCatching {
            db.withTransaction {
                val id = db.clinicExpenseDao().insert(
                    ClinicExpenseEntity(
                        category = category,
                        description = cleanDesc,
                        amountPaise = amountPaise,
                        paymentMode = if (paymentMode == PaymentModes.UPI) PaymentModes.UPI else PaymentModes.CASH,
                        expenseDate = expenseDateEpochDay,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                db.auditLogDao().insert(
                    AuditLogEntity(
                        entityType = "EXPENSE",
                        entityId = id,
                        action = AuditActions.CREATE,
                        summaryNote = "$cleanDesc - ${CurrencyFormatter.formatPaise(amountPaise)}",
                        actorRole = actorRole,
                        timestamp = now
                    )
                )
                id
            }
        }.fold(
            onSuccess = { AppResult.Success(it) },
            onFailure = { AppResult.Error("Kharcha save nahi ho saka.", it) }
        )
    }

    suspend fun softDeleteExpense(id: Long, actorRole: String = ActorRoles.OWNER): AppResult<Unit> =
        runCatching {
            val now = System.currentTimeMillis()
            db.withTransaction {
                db.clinicExpenseDao().softDelete(id, now)
                db.auditLogDao().insert(
                    AuditLogEntity(
                        entityType = "EXPENSE",
                        entityId = id,
                        action = AuditActions.SOFT_DELETE,
                        summaryNote = "Expense deleted",
                        actorRole = actorRole,
                        timestamp = now
                    )
                )
            }
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Error("Kharcha hatane me dikkat aayi.", it) }
        )

    // Wholesaler / Agency Udhaar (Layer 3)
    fun observeWholesalers(): Flow<List<WholesalerEntity>> =
        db.wholesalerDao().observeAllActive()

    fun observeTotalWholesalerOutstanding(): Flow<Long> =
        db.wholesalerLedgerDao().observeTotalOutstanding()

    fun observeWholesalerPassbook(wholesalerId: Long): Flow<List<WholesalerLedgerEntity>> =
        db.wholesalerLedgerDao().observePassbook(wholesalerId)

    suspend fun getWholesalerBalance(wholesalerId: Long): Long =
        db.wholesalerLedgerDao().getBalanceForWholesaler(wholesalerId)

    suspend fun saveWholesaler(
        name: String,
        phone: String?,
        addressNote: String?
    ): AppResult<Long> {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return AppResult.Error("Agency / Wholesaler ka naam dalein.")
        val now = System.currentTimeMillis()
        return runCatching {
            db.wholesalerDao().insert(
                WholesalerEntity(
                    name = cleanName,
                    phone = phone?.trim()?.ifEmpty { null },
                    addressNote = addressNote?.trim()?.ifEmpty { null },
                    createdAt = now,
                    updatedAt = now
                )
            )
        }.fold(
            onSuccess = { AppResult.Success(it) },
            onFailure = { AppResult.Error("Wholesaler save nahi ho saka.", it) }
        )
    }

    suspend fun recordWholesalerLedgerEntry(
        wholesalerId: Long,
        amountPaise: Long,
        isPayment: Boolean,
        paymentMode: String,
        billRef: String?,
        billPhotoPath: String?,
        note: String?
    ): AppResult<Unit> {
        if (amountPaise <= 0L) return AppResult.Error("Sahi amount dalein.")
        val now = System.currentTimeMillis()
        val today = DateFormatters.todayEpochDay()
        val delta = if (isPayment) -amountPaise else amountPaise
        val entryType = if (isPayment) WholesalerEntryTypes.PAYMENT else WholesalerEntryTypes.PURCHASE_DUE
        val safeMode = when {
            !isPayment -> PaymentModes.UDHAAR
            paymentMode == PaymentModes.UPI -> PaymentModes.UPI
            else -> PaymentModes.CASH
        }

        return runCatching {
            db.withTransaction {
                val prev = db.wholesalerLedgerDao().getBalanceForWholesaler(wholesalerId)
                db.wholesalerLedgerDao().insert(
                    WholesalerLedgerEntity(
                        wholesalerId = wholesalerId,
                        deltaPaise = delta,
                        balanceAfterPaise = prev + delta,
                        entryType = entryType,
                        paymentMode = safeMode,
                        billRef = billRef?.trim()?.ifEmpty { null },
                        billPhotoPath = billPhotoPath,
                        entryDate = today,
                        note = note?.trim()?.ifEmpty { null } ?: if (isPayment) "Agency Payment ($safeMode)" else "Bill Udhaar",
                        entryTimestamp = now
                    )
                )
            }
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Error("Agency entry save nahi ho saki.", it) }
        )
    }
}
