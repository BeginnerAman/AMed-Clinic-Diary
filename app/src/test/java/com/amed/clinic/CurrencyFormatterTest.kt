package com.amed.clinic

import com.amed.clinic.core.format.CurrencyFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CurrencyFormatterTest {
    @Test
    fun formatsWholeAndDecimalIndianRupees() {
        assertEquals("₹0", CurrencyFormatter.formatPaise(0L))
        assertEquals("₹50", CurrencyFormatter.formatPaise(5000L))
        assertEquals("₹1,250", CurrencyFormatter.formatPaise(125000L))
        assertEquals("₹1,25,000", CurrencyFormatter.formatPaise(12500000L))
        assertEquals("₹99.50", CurrencyFormatter.formatPaise(9950L))
        assertEquals("-₹45", CurrencyFormatter.formatPaise(-4500L))
        assertEquals("1,250", CurrencyFormatter.formatPaise(125000L, includeSymbol = false))
    }

    @Test
    fun parsesRupeeStringsSafely() {
        assertEquals(0L, CurrencyFormatter.parseRupeesToPaise(""))
        assertEquals(15000L, CurrencyFormatter.parseRupeesToPaise("150"))
        assertEquals(125050L, CurrencyFormatter.parseRupeesToPaise("₹1,250.5"))
        assertEquals(1025L, CurrencyFormatter.parseRupeesToPaise("10.25"))
        assertNull(CurrencyFormatter.parseRupeesToPaise("-50"))
        assertNull(CurrencyFormatter.parseRupeesToPaise("12.3.4"))
        assertNull(CurrencyFormatter.parseRupeesToPaise("abc"))
        assertNull(CurrencyFormatter.parseRupeesToPaise("999999999999999999"))
    }
}
