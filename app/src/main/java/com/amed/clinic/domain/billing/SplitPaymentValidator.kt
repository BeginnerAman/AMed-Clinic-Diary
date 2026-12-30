package com.amed.clinic.domain.billing

import com.amed.clinic.core.format.CurrencyFormatter
import com.amed.clinic.domain.model.PaymentModes

data class PaymentBreakdown(
    val totalAmountPaise: Long,
    val discountPaise: Long,
    val netAmountPaise: Long,
    val paidCashPaise: Long,
    val paidUpiPaise: Long,
    val udhaarPaise: Long,
    val isFree: Boolean,
    val summaryMode: String
)

sealed interface PaymentValidationResult {
    data class Valid(val breakdown: PaymentBreakdown) : PaymentValidationResult
    data class Invalid(val message: String) : PaymentValidationResult
}

/**
 * Pure Kotlin payment validator ensuring `cash + upi + udhaar == total - discount`
 * in exact `Long` paise.
 */
object SplitPaymentValidator {

    fun validateSingleMode(
        totalAmountPaise: Long,
        discountPaise: Long,
        mode: String
    ): PaymentValidationResult {
        if (totalAmountPaise < 0L || discountPaise < 0L) {
            return PaymentValidationResult.Invalid("Amount cannot be negative.")
        }
        if (discountPaise > totalAmountPaise) {
            return PaymentValidationResult.Invalid("Discount cannot exceed total bill.")
        }

        if (mode == PaymentModes.MUFT) {
            return PaymentValidationResult.Valid(
                PaymentBreakdown(
                    totalAmountPaise = totalAmountPaise,
                    discountPaise = totalAmountPaise,
                    netAmountPaise = 0L,
                    paidCashPaise = 0L,
                    paidUpiPaise = 0L,
                    udhaarPaise = 0L,
                    isFree = true,
                    summaryMode = PaymentModes.MUFT
                )
            )
        }

        if (totalAmountPaise == 0L) {
            return PaymentValidationResult.Invalid("Enter bill amount (or select Free).")
        }

        val net = totalAmountPaise - discountPaise
        val cash = if (mode == PaymentModes.CASH) net else 0L
        val upi = if (mode == PaymentModes.UPI) net else 0L
        val udhaar = if (mode == PaymentModes.UDHAAR) net else 0L

        return PaymentValidationResult.Valid(
            PaymentBreakdown(
                totalAmountPaise = totalAmountPaise,
                discountPaise = discountPaise,
                netAmountPaise = net,
                paidCashPaise = cash,
                paidUpiPaise = upi,
                udhaarPaise = udhaar,
                isFree = false,
                summaryMode = if (mode == PaymentModes.CASH || mode == PaymentModes.UPI || mode == PaymentModes.UDHAAR) {
                    mode
                } else {
                    PaymentModes.CASH
                }
            )
        )
    }

    fun validateSplit(
        totalAmountPaise: Long,
        discountPaise: Long,
        cashPaise: Long,
        upiPaise: Long,
        udhaarPaise: Long
    ): PaymentValidationResult {
        if (totalAmountPaise < 0L || discountPaise < 0L || cashPaise < 0L || upiPaise < 0L || udhaarPaise < 0L) {
            return PaymentValidationResult.Invalid("Amount cannot be negative.")
        }
        if (discountPaise > totalAmountPaise) {
            return PaymentValidationResult.Invalid("Discount cannot exceed total bill.")
        }
        if (totalAmountPaise == 0L) {
            return PaymentValidationResult.Invalid("Enter bill amount (or turn off Split and select Free).")
        }

        val net = totalAmountPaise - discountPaise
        val sum = cashPaise + upiPaise + udhaarPaise
        if (sum != net) {
            val diff = net - sum
            val hint = if (diff > 0L) {
                "${CurrencyFormatter.formatPaise(diff)} remaining"
            } else {
                "${CurrencyFormatter.formatPaise(-diff)} over total"
            }
            return PaymentValidationResult.Invalid("Split mismatch: $hint.")
        }

        val nonZeroModes = listOf(cashPaise > 0L, upiPaise > 0L, udhaarPaise > 0L).count { it }
        val mode = when {
            net == 0L -> PaymentModes.MUFT
            nonZeroModes > 1 -> PaymentModes.SPLIT
            cashPaise > 0L -> PaymentModes.CASH
            upiPaise > 0L -> PaymentModes.UPI
            else -> PaymentModes.UDHAAR
        }

        return PaymentValidationResult.Valid(
            PaymentBreakdown(
                totalAmountPaise = totalAmountPaise,
                discountPaise = discountPaise,
                netAmountPaise = net,
                paidCashPaise = cashPaise,
                paidUpiPaise = upiPaise,
                udhaarPaise = udhaarPaise,
                isFree = (net == 0L),
                summaryMode = mode
            )
        )
    }
}
