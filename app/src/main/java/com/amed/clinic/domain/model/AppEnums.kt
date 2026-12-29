package com.amed.clinic.domain.model

import kotlinx.serialization.Serializable

object UnitTypes {
    const val TABLET = "TABLET"
    const val CAPSULE = "CAPSULE"
    const val ML = "ML"
    const val INJECTION = "INJECTION"
    const val BOTTLE = "BOTTLE"
    const val SACHET = "SACHET"
    const val TUBE = "TUBE"
    const val DROP = "DROP"

    val ALL = listOf(TABLET, CAPSULE, ML, INJECTION, BOTTLE, SACHET, TUBE, DROP)

    fun singularLabel(unitType: String): String = when (unitType) {
        TABLET -> "goli"
        CAPSULE -> "capsule"
        ML -> "ml"
        INJECTION -> "inj"
        BOTTLE -> "bottle"
        SACHET -> "packet"
        TUBE -> "tube"
        DROP -> "bottle"
        else -> "unit"
    }

    fun packLabel(unitType: String, unitsPerStrip: Int): String {
        if (unitsPerStrip <= 1) return singularLabel(unitType)
        return when (unitType) {
            TABLET, CAPSULE -> "patta"
            INJECTION -> "box"
            SACHET -> "box"
            else -> "pack"
        }
    }

    fun pluralPackLabel(unitType: String, unitsPerStrip: Int): String {
        if (unitsPerStrip <= 1) return singularLabel(unitType)
        return when (unitType) {
            TABLET, CAPSULE -> "patte"
            INJECTION, SACHET -> "box"
            else -> "pack"
        }
    }
}

object PaymentModes {
    const val CASH = "CASH"
    const val UPI = "UPI"
    const val UDHAAR = "UDHAAR"
    const val MUFT = "MUFT"
    const val SPLIT = "SPLIT"
    const val ADJUST = "ADJUST"
}

object VisitEntryTypes {
    const val VISIT = "VISIT"
    const val RETURN = "RETURN"
}

object VisitItemTypes {
    const val MEDICINE = "MEDICINE"
    const val SERVICE = "SERVICE"
}

object StockLedgerReasons {
    const val OPENING = "OPENING"
    const val SALE = "SALE"
    const val RETURN = "RETURN"
    const val PURCHASE = "PURCHASE"
    const val ADJUST = "ADJUST"
    const val UNDO_REVERT = "UNDO_REVERT"
    const val SAMPLE_PURGE = "SAMPLE_PURGE"
}

object UdhaarEntryTypes {
    const val BILL_DUE = "BILL_DUE"
    const val REPAYMENT = "REPAYMENT"
    const val RETURN_CREDIT = "RETURN_CREDIT"
    const val ADJUSTMENT = "ADJUSTMENT"
    const val OPENING = "OPENING"
}

object WholesalerEntryTypes {
    const val PURCHASE_DUE = "PURCHASE_DUE"
    const val PAYMENT = "PAYMENT"
    const val RETURN_CREDIT = "RETURN_CREDIT"
    const val ADJUSTMENT = "ADJUSTMENT"
}

object ActorRoles {
    const val OWNER = "OWNER"
    const val HELPER = "HELPER"
}

object AuditActions {
    const val CREATE = "CREATE"
    const val UPDATE = "UPDATE"
    const val SOFT_DELETE = "SOFT_DELETE"
    const val RESTORE = "RESTORE"
    const val PURGE = "PURGE"
    const val RETURN = "RETURN"
    const val SETTINGS = "SETTINGS"
}

@Serializable
data class BatchAllocation(
    val batchId: Long?,
    val qtyUnits: Int,
    val wasExpired: Boolean = false,
    val wasUnbatchedShortage: Boolean = false
)

enum class StockWarningType {
    NONE,
    LOW_STOCK,
    ZERO_STOCK,
    EXPIRED_USED,
    EXPIRED_AVAILABLE
}

sealed interface AppResult<out T> {
    data class Success<T>(val data: T) : AppResult<T>
    data class Error(val message: String, val cause: Throwable? = null) : AppResult<Nothing>
}
