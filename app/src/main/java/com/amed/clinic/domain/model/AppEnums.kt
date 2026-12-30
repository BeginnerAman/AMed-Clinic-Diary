package com.amed.clinic.domain.model

import kotlinx.serialization.Serializable

object UnitTypes {
    const val TABLET = "TABLET"
    const val CAPSULE = "CAPSULE"
    const val SYRUP = "SYRUP"
    const val ML = "ML"
    const val INJECTION = "INJECTION"
    const val VIAL = "VIAL"
    const val BOTTLE = "BOTTLE"
    const val SACHET = "SACHET"
    const val POWDER = "POWDER"
    const val TUBE = "TUBE"
    const val CREAM = "CREAM"
    const val GEL = "GEL"
    const val DROP = "DROP"
    const val SPRAY = "SPRAY"
    const val INHALER = "INHALER"
    const val PATCH = "PATCH"
    const val PIECE = "PIECE"
    const val OTHER = "OTHER"

    val COMMON = listOf(TABLET, CAPSULE, SYRUP, ML, INJECTION, BOTTLE, SACHET, TUBE)
    val ALL = listOf(
        TABLET, CAPSULE, SYRUP, ML, INJECTION, VIAL,
        BOTTLE, SACHET, POWDER, TUBE, CREAM, GEL,
        DROP, SPRAY, INHALER, PATCH, PIECE, OTHER
    )

    fun displayLabel(unitType: String): String = when (unitType) {
        TABLET -> "Tablet"
        CAPSULE -> "Capsule"
        SYRUP -> "Syrup"
        ML -> "mL"
        INJECTION -> "Injection"
        VIAL -> "Vial"
        BOTTLE -> "Bottle"
        SACHET -> "Sachet"
        POWDER -> "Powder"
        TUBE -> "Tube"
        CREAM -> "Cream"
        GEL -> "Gel"
        DROP -> "Drop"
        SPRAY -> "Spray"
        INHALER -> "Inhaler"
        PATCH -> "Patch"
        PIECE -> "Piece"
        OTHER -> "Other"
        else -> unitType.trim().ifEmpty { "Other" }.replaceFirstChar { it.uppercase() }
    }

    fun isStandard(unitType: String): Boolean = ALL.any { it.equals(unitType, ignoreCase = true) } && unitType != OTHER

    fun singularLabel(unitType: String): String = when (unitType.uppercase()) {
        TABLET -> "tab"
        CAPSULE -> "cap"
        SYRUP -> "btl"
        ML -> "ml"
        INJECTION -> "inj"
        VIAL -> "vial"
        BOTTLE -> "bottle"
        SACHET -> "sachet"
        POWDER -> "pack"
        TUBE -> "tube"
        CREAM -> "tube"
        GEL -> "tube"
        DROP -> "bottle"
        SPRAY -> "spray"
        INHALER -> "inhaler"
        PATCH -> "patch"
        PIECE -> "pc"
        OTHER -> "unit"
        else -> unitType.trim().lowercase().ifEmpty { "unit" }
    }

    fun packLabel(unitType: String, unitsPerStrip: Int): String {
        if (unitsPerStrip <= 1) return singularLabel(unitType)
        return when (unitType.uppercase()) {
            TABLET, CAPSULE -> "strip"
            INJECTION, VIAL, SACHET, PATCH -> "box"
            else -> "pack"
        }
    }

    fun pluralPackLabel(unitType: String, unitsPerStrip: Int): String {
        if (unitsPerStrip <= 1) return singularLabel(unitType)
        return when (unitType.uppercase()) {
            TABLET, CAPSULE -> "strips"
            INJECTION, VIAL, SACHET, PATCH -> "boxes"
            else -> "packs"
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

    fun displayLabel(mode: String): String = when (mode.uppercase()) {
        CASH -> "Cash"
        UPI -> "UPI"
        UDHAAR -> "Due"
        MUFT -> "Free"
        SPLIT -> "Split"
        ADJUST -> "Adjusted"
        else -> mode.lowercase().replaceFirstChar { it.uppercase() }
    }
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
