package com.amed.clinic

import com.amed.clinic.core.security.PinSecurity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinSecurityTest {
    @Test
    fun hashesAndVerifiesOwnerPinWithUniqueSalt() {
        val (hash1, salt1) = PinSecurity.hashPin("4321")
        val (hash2, salt2) = PinSecurity.hashPin("4321")

        assertNotEquals(salt1, salt2)
        assertNotEquals(hash1, hash2)
        assertTrue(PinSecurity.verifyPin("4321", hash1, salt1))
        assertTrue(PinSecurity.verifyPin("4321", hash2, salt2))
        assertFalse(PinSecurity.verifyPin("9999", hash1, salt1))
        assertFalse(PinSecurity.verifyPin("", hash1, salt1))
    }
}
