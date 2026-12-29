package com.amed.clinic.data.repository

import android.database.sqlite.SQLiteFullException
import androidx.room.withTransaction
import com.amed.clinic.core.format.CurrencyFormatter
import com.amed.clinic.core.format.DateFormatters
import com.amed.clinic.core.search.FuzzySearchMatcher
import com.amed.clinic.data.local.db.AMedDatabase
import com.amed.clinic.data.local.db.dao.PatientWithBalance
import com.amed.clinic.data.local.db.entities.AuditLogEntity
import com.amed.clinic.data.local.db.entities.PatientEntity
import com.amed.clinic.data.local.db.entities.UdhaarLedgerEntity
import com.amed.clinic.data.local.db.entities.VisitEntity
import com.amed.clinic.domain.model.ActorRoles
import com.amed.clinic.domain.model.AppResult
import com.amed.clinic.domain.model.AuditActions
import com.amed.clinic.domain.model.PaymentModes
import com.amed.clinic.domain.model.UdhaarEntryTypes
import com.amed.clinic.domain.model.VisitItemTypes
import kotlinx.coroutines.flow.Flow
import java.io.IOException

data class RepaymentResult(
    val ledgerEntryId: Long,
    val patientId: Long,
    val patientName: String,
    val patientPhone: String?,
    val paidPaise: Long,
    val remainingBalancePaise: Long,
    val paymentMode: String,
    val receiptText: String
)

class PatientRepository(private val db: AMedDatabase) {

    fun observePatientsWithBalance(): Flow<List<PatientWithBalance>> =
        db.patientDao().observeAllWithBalance()

    fun observeTotalOutstandingUdhaar(): Flow<Long> =
        db.udhaarLedgerDao().observeTotalOutstanding()

    fun observeVisitsForPatient(patientId: Long): Flow<List<VisitEntity>> =
        db.visitDao().observeVisitsForPatient(patientId)

    fun observeUdhaarPassbook(patientId: Long): Flow<List<UdhaarLedgerEntity>> =
        db.udhaarLedgerDao().observePassbookForPatient(patientId)

    fun observeBalanceForPatient(patientId: Long): Flow<Long> =
        db.udhaarLedgerDao().observeBalanceForPatient(patientId)

    suspend fun getPatientById(id: Long): PatientEntity? =
        db.patientDao().getById(id)

    suspend fun updatePatient(
        id: Long,
        name: String,
        phone: String?,
        guardianName: String?,
        villageArea: String?,
        age: Int?,
        notes: String?,
        actorRole: String = ActorRoles.OWNER
    ): AppResult<Unit> {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return AppResult.Error("Patient ka naam zaroori hai.")

        return runCatching {
            val now = System.currentTimeMillis()
            db.withTransaction {
                val existing = db.patientDao().getById(id)
                    ?: throw IllegalStateException("Patient nahi mila.")
                val cleanPhone = phone?.trim()?.ifEmpty { null }
                val cleanGuardian = guardianName?.trim()?.ifEmpty { null }
                val cleanVillage = villageArea?.trim()?.ifEmpty { null }
                val cleanNotes = notes?.trim()?.ifEmpty { null }
                val normalized = FuzzySearchMatcher.normalize(
                    listOfNotNull(cleanName, cleanGuardian, cleanVillage, cleanPhone).joinToString(" ")
                )
                db.patientDao().update(
                    existing.copy(
                        name = cleanName,
                        nameNormalized = normalized,
                        phone = cleanPhone,
                        guardianName = cleanGuardian,
                        villageArea = cleanVillage,
                        age = age?.takeIf { it in 0..130 },
                        notes = cleanNotes,
                        updatedAt = now
                    )
                )
                db.auditLogDao().insert(
                    AuditLogEntity(
                        entityType = "PATIENT",
                        entityId = id,
                        action = AuditActions.UPDATE,
                        summaryNote = "Profile updated: $cleanName",
                        actorRole = actorRole,
                        timestamp = now
                    )
                )
            }
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Error(it.message ?: "Patient update nahi ho saka.", it) }
        )
    }

    suspend fun softDeletePatient(id: Long, actorRole: String = ActorRoles.OWNER): AppResult<Unit> =
        runCatching {
            val now = System.currentTimeMillis()
            db.withTransaction {
                val existing = db.patientDao().getById(id) ?: return@withTransaction
                db.patientDao().softDelete(id, now)
                db.auditLogDao().insert(
                    AuditLogEntity(
                        entityType = "PATIENT",
                        entityId = id,
                        action = AuditActions.SOFT_DELETE,
                        summaryNote = "Soft deleted: ${existing.name}",
                        actorRole = actorRole,
                        timestamp = now
                    )
                )
            }
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Error("Patient hatane me dikkat aayi.", it) }
        )

    /**
     * Builds a fresh bill draft from the patient's latest non-deleted visit
     * ("Pichli Baar Wali Dawa" - 1-tap repeat flow).
     */
    suspend fun buildRepeatVisitDraft(patientId: Long): AppResult<VisitDraftPayload> = runCatching {
        val patient = db.patientDao().getById(patientId)
            ?: throw IllegalStateException("Patient nahi mila.")
        val lastVisit = db.visitDao().getLatestVisitForPatient(patientId)
        val items = if (lastVisit != null) {
            db.visitDao().getItemsForVisit(lastVisit.id).mapIndexed { idx, row ->
                DraftBillItem(
                    key = when {
                        row.itemType == VisitItemTypes.MEDICINE && row.medicineId != null -> "med_${row.medicineId}"
                        row.itemType == VisitItemTypes.SERVICE && row.serviceId != null -> "svc_${row.serviceId}"
                        else -> "rep_$idx"
                    },
                    itemType = row.itemType,
                    medicineId = row.medicineId,
                    serviceId = row.serviceId,
                    name = row.itemNameSnapshot,
                    qtyUnits = row.qtyUnits.coerceAtLeast(1),
                    unitLabel = row.unitLabelSnapshot,
                    unitPricePaise = row.unitPricePaise,
                    dosageNote = row.dosageNote
                )
            }
        } else {
            emptyList()
        }

        VisitDraftPayload(
            selectedPatientId = patient.id,
            patientName = patient.name,
            patientPhone = patient.phone.orEmpty(),
            guardianName = patient.guardianName.orEmpty(),
            villageArea = patient.villageArea.orEmpty(),
            ageText = patient.age?.toString().orEmpty(),
            complaintNote = lastVisit?.complaintNote?.let { "Repeat: $it" }.orEmpty(),
            items = items,
            paymentMode = PaymentModes.CASH
        )
    }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(it.message ?: "Pichli parchi load nahi ho saki.", it) }
    )

    /**
     * Separate "+ Jama Karein" partial Udhaar repayment flow.
     * NEVER modifies old bills; strictly appends a negative REPAYMENT row to immutable udhaar_ledger.
     */
    suspend fun recordUdhaarRepayment(
        patientId: Long,
        amountPaise: Long,
        paymentMode: String,
        note: String?,
        clinicName: String,
        doctorName: String,
        actorRole: String = ActorRoles.OWNER
    ): AppResult<RepaymentResult> {
        if (amountPaise <= 0L) {
            return AppResult.Error("Sahi jama amount dalein.")
        }
        val safeMode = if (paymentMode == PaymentModes.UPI) PaymentModes.UPI else PaymentModes.CASH
        val now = System.currentTimeMillis()
        val today = DateFormatters.todayEpochDay()

        return try {
            val res = db.withTransaction {
                val patient = db.patientDao().getById(patientId)
                    ?: throw IllegalStateException("Patient nahi mila.")
                val prevBalance = db.udhaarLedgerDao().getBalanceForPatient(patientId)
                val newBalance = prevBalance - amountPaise
                val entryNote = note?.trim()?.ifEmpty { null } ?: "Udhaar jama ($safeMode)"

                val ledgerId = db.udhaarLedgerDao().insert(
                    UdhaarLedgerEntity(
                        patientId = patientId,
                        visitId = null,
                        deltaPaise = -amountPaise,
                        balanceAfterPaise = newBalance,
                        entryType = UdhaarEntryTypes.REPAYMENT,
                        paymentMode = safeMode,
                        entryDate = today,
                        note = entryNote,
                        isSample = false,
                        entryTimestamp = now,
                        actorRole = actorRole
                    )
                )

                db.auditLogDao().insert(
                    AuditLogEntity(
                        entityType = "UDHAAR",
                        entityId = ledgerId,
                        action = AuditActions.CREATE,
                        summaryNote = "${patient.name} jama ${CurrencyFormatter.formatPaise(amountPaise)} ($safeMode)",
                        actorRole = actorRole,
                        timestamp = now
                    )
                )

                RepaymentResult(
                    ledgerEntryId = ledgerId,
                    patientId = patientId,
                    patientName = patient.name,
                    patientPhone = patient.phone,
                    paidPaise = amountPaise,
                    remainingBalancePaise = newBalance,
                    paymentMode = safeMode,
                    receiptText = buildRepaymentReceiptText(
                        clinicName = clinicName,
                        doctorName = doctorName,
                        patientName = patient.name,
                        paidPaise = amountPaise,
                        paymentMode = safeMode,
                        remainingBalancePaise = newBalance,
                        entryDate = today
                    )
                )
            }
            AppResult.Success(res)
        } catch (e: SQLiteFullException) {
            AppResult.Error("Phone me jagah kam hai - thodi files hata kar dubara try karein.", e)
        } catch (e: IOException) {
            AppResult.Error("Phone me jagah kam hai - thodi files hata kar dubara try karein.", e)
        } catch (e: Exception) {
            AppResult.Error(e.message ?: "Jama entry save nahi ho saki.", e)
        }
    }

    /**
     * Reverses an erroneous repayment by appending a positive ADJUSTMENT entry (never deletes ledger history).
     */
    suspend fun undoRepayment(
        patientId: Long,
        amountPaise: Long,
        actorRole: String = ActorRoles.OWNER
    ): AppResult<Unit> = runCatching {
        val now = System.currentTimeMillis()
        db.withTransaction {
            val prevBalance = db.udhaarLedgerDao().getBalanceForPatient(patientId)
            db.udhaarLedgerDao().insert(
                UdhaarLedgerEntity(
                    patientId = patientId,
                    visitId = null,
                    deltaPaise = amountPaise,
                    balanceAfterPaise = prevBalance + amountPaise,
                    entryType = UdhaarEntryTypes.ADJUSTMENT,
                    paymentMode = PaymentModes.ADJUST,
                    entryDate = DateFormatters.todayEpochDay(),
                    note = "Undo jama entry",
                    isSample = false,
                    entryTimestamp = now,
                    actorRole = actorRole
                )
            )
        }
    }.fold(
        onSuccess = { AppResult.Success(Unit) },
        onFailure = { AppResult.Error("Undo karne me dikkat aayi.", it) }
    )

    fun buildRepaymentReceiptText(
        clinicName: String,
        doctorName: String,
        patientName: String,
        paidPaise: Long,
        paymentMode: String,
        remainingBalancePaise: Long,
        entryDate: Long
    ): String = buildString {
        appendLine("AMed - Clinic Diary")
        if (clinicName.isNotBlank()) appendLine(clinicName)
        if (doctorName.isNotBlank()) appendLine("Dr. $doctorName")
        appendLine("------------------------")
        appendLine("Jama Raseed (Payment Receipt)")
        appendLine("Patient: $patientName")
        appendLine("Date: ${DateFormatters.formatEpochDay(entryDate)}")
        appendLine("Jama Kiya: ${CurrencyFormatter.formatPaise(paidPaise)} ($paymentMode)")
        if (remainingBalancePaise > 0L) {
            appendLine("Baaki Udhaar: ${CurrencyFormatter.formatPaise(remainingBalancePaise)}")
        } else {
            appendLine("Hisab: Saaf (Zero Due)")
        }
    }.trimEnd()

    fun buildUdhaarReminderText(
        clinicName: String,
        doctorName: String,
        patientName: String,
        duePaise: Long
    ): String = buildString {
        appendLine("AMed - Clinic Diary")
        if (clinicName.isNotBlank()) appendLine(clinicName)
        if (doctorName.isNotBlank()) appendLine("Dr. $doctorName")
        appendLine("------------------------")
        appendLine("Namaste $patientName ji,")
        appendLine("Clinic par aapka ${CurrencyFormatter.formatPaise(duePaise)} udhaar baaki hai.")
        appendLine("Kripya suvidha anusar jama karwa dein. Dhanyavaad.")
    }.trimEnd()
}
