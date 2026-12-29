package com.amed.clinic.core.security

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure Kotlin/JDK authenticated encryption for Layer 3 `.amedbak` exports.
 * Format: `AMEDBAK1` (8 bytes) | salt (16 bytes) | iv (12 bytes) | AES-256-GCM ciphertext+tag.
 */
object BackupCrypto {
    private val MAGIC = "AMEDBAK1".toByteArray(Charsets.US_ASCII)
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val TAG_BITS = 128
    private const val PBKDF2_ITERS = 20_000
    private const val KEY_BITS = 256
    private const val HEADER_LEN = 8 + SALT_LEN + IV_LEN

    fun isEncryptedBackup(bytes: ByteArray): Boolean {
        if (bytes.size < MAGIC.size) return false
        for (i in MAGIC.indices) {
            if (bytes[i] != MAGIC[i]) return false
        }
        return true
    }

    fun encrypt(plainBytes: ByteArray, pin: String): Result<ByteArray> = runCatching {
        require(pin.length >= 4) { "Backup PIN kam se kam 4 digit ka hona chahiye." }
        val rng = SecureRandom()
        val salt = ByteArray(SALT_LEN).also { rng.nextBytes(it) }
        val iv = ByteArray(IV_LEN).also { rng.nextBytes(it) }
        val key = deriveKey(pin, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val cipherBytes = cipher.doFinal(plainBytes)

        ByteArray(HEADER_LEN + cipherBytes.size).also { out ->
            System.arraycopy(MAGIC, 0, out, 0, MAGIC.size)
            System.arraycopy(salt, 0, out, MAGIC.size, SALT_LEN)
            System.arraycopy(iv, 0, out, MAGIC.size + SALT_LEN, IV_LEN)
            System.arraycopy(cipherBytes, 0, out, HEADER_LEN, cipherBytes.size)
        }
    }

    fun decrypt(encryptedBytes: ByteArray, pin: String): Result<ByteArray> = runCatching {
        require(isEncryptedBackup(encryptedBytes)) { "Ye valid encrypted AMed backup file nahi hai." }
        require(encryptedBytes.size > HEADER_LEN + 16) { "Backup file adhoori ya kharab hai." }

        val salt = encryptedBytes.copyOfRange(MAGIC.size, MAGIC.size + SALT_LEN)
        val iv = encryptedBytes.copyOfRange(MAGIC.size + SALT_LEN, HEADER_LEN)
        val cipherBytes = encryptedBytes.copyOfRange(HEADER_LEN, encryptedBytes.size)
        val key = deriveKey(pin, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        cipher.doFinal(cipherBytes)
    }

    private fun deriveKey(pin: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERS, KEY_BITS)
        val keyBytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(keyBytes, "AES")
    }
}
