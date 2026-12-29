package com.amed.clinic

import org.junit.Assert.assertEquals
import org.junit.Test

class SmokeTest {
    @Test
    fun paiseConversionSanity() {
        val rupees = 150L
        val paise = rupees * 100L
        assertEquals(15000L, paise)
    }
}
