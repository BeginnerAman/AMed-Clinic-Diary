package com.amed.clinic

import com.amed.clinic.core.security.BackupCrypto
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCryptoTest {
    @Test
    fun encryptsAndDecryptsRoundTripAndRejectsBadPin() {
        val sample = "AMed clinic backup payload - 12345".toByteArray(Charsets.UTF_8)
        val encrypted = BackupCrypto.encrypt(sample, "4567").getOrThrow()

        assertTrue(BackupCrypto.isEncryptedBackup(encrypted))
        assertFalse(BackupCrypto.isEncryptedBackup(sample))

        val decrypted = BackupCrypto.decrypt(encrypted, "4567").getOrThrow()
        assertArrayEquals(sample, decrypted)

        // Wrong PIN rejected
        assertTrue(BackupCrypto.decrypt(encrypted, "9999").isFailure)

        // Corrupted ciphertext rejected
        val corrupted = encrypted.copyOf()
        corrupted[corrupted.lastIndex] = (corrupted.last().toInt() xor 0xFF).toByte()
        assertTrue(BackupCrypto.decrypt(corrupted, "4567").isFailure)
    }
}
