package com.amed.clinic

import com.amed.clinic.domain.billing.PaymentValidationResult
import com.amed.clinic.domain.billing.SplitPaymentValidator
import com.amed.clinic.domain.model.PaymentModes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitPaymentValidatorTest {
    @Test
    fun validatesSingleModesAndMuft() {
        val cash = SplitPaymentValidator.validateSingleMode(15000L, 1000L, PaymentModes.CASH)
        assertTrue(cash is PaymentValidationResult.Valid)
        cash as PaymentValidationResult.Valid
        assertEquals(14000L, cash.breakdown.paidCashPaise)
        assertEquals(0L, cash.breakdown.udhaarPaise)

        val muft = SplitPaymentValidator.validateSingleMode(15000L, 0L, PaymentModes.MUFT)
        assertTrue(muft is PaymentValidationResult.Valid)
        muft as PaymentValidationResult.Valid
        assertTrue(muft.breakdown.isFree)
        assertEquals(0L, muft.breakdown.netAmountPaise)
    }

    @Test
    fun validatesSplitSumAndRejectsMismatch() {
        val ok = SplitPaymentValidator.validateSplit(
            totalAmountPaise = 20000L,
            discountPaise = 2000L,
            cashPaise = 10000L,
            upiPaise = 5000L,
            udhaarPaise = 3000L
        )
        assertTrue(ok is PaymentValidationResult.Valid)
        ok as PaymentValidationResult.Valid
        assertEquals(PaymentModes.SPLIT, ok.breakdown.summaryMode)

        val mismatch = SplitPaymentValidator.validateSplit(
            totalAmountPaise = 20000L,
            discountPaise = 0L,
            cashPaise = 10000L,
            upiPaise = 5000L,
            udhaarPaise = 0L
        )
        assertTrue(mismatch is PaymentValidationResult.Invalid)
        mismatch as PaymentValidationResult.Invalid
        assertTrue(mismatch.message.contains("₹50"))
    }

    @Test
    fun rejectsNegativeAndExcessDiscount() {
        assertTrue(SplitPaymentValidator.validateSingleMode(-100L, 0L, PaymentModes.CASH) is PaymentValidationResult.Invalid)
        assertTrue(SplitPaymentValidator.validateSingleMode(5000L, 6000L, PaymentModes.CASH) is PaymentValidationResult.Invalid)
    }

    @Test
    fun rejectsZeroNonFreeBillAndAllowsZeroFree() {
        assertTrue(SplitPaymentValidator.validateSingleMode(0L, 0L, PaymentModes.CASH) is PaymentValidationResult.Invalid)
        assertTrue(SplitPaymentValidator.validateSingleMode(0L, 0L, PaymentModes.UPI) is PaymentValidationResult.Invalid)
        assertTrue(SplitPaymentValidator.validateSingleMode(0L, 0L, PaymentModes.UDHAAR) is PaymentValidationResult.Invalid)
        assertTrue(SplitPaymentValidator.validateSplit(0L, 0L, 0L, 0L, 0L) is PaymentValidationResult.Invalid)
        assertTrue(SplitPaymentValidator.validateSingleMode(0L, 0L, PaymentModes.MUFT) is PaymentValidationResult.Valid)
    }
}
