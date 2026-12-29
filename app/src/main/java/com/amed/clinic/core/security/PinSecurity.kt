package com.amed.clinic.core.security

import com.amed.clinic.domain.model.ActorRoles
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Pure Kotlin/JDK salted PBKDF2WithHmacSHA256 Owner PIN security.
 * Compatible with Android minSdk 26+ AND JVM unit tests.
 */
object PinSecurity {
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 10_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16

    fun hashPin(pin: String): Pair<String, String> {
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)
        val hash = derive(pin, salt)
        val encoder = Base64.getEncoder()
        return encoder.encodeToString(hash) to encoder.encodeToString(salt)
    }

    fun verifyPin(pin: String, storedHashBase64: String, storedSaltBase64: String): Boolean {
        if (pin.isEmpty() || storedHashBase64.isEmpty() || storedSaltBase64.isEmpty()) return false
        return runCatching {
            val decoder = Base64.getDecoder()
            val expectedHash = decoder.decode(storedHashBase64)
            val salt = decoder.decode(storedSaltBase64)
            val actualHash = derive(pin, salt)
            MessageDigest.isEqual(expectedHash, actualHash)
        }.getOrDefault(false)
    }

    private fun derive(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        return SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
    }
}

/**
 * Tracks whether the active app session is unlocked as OWNER or restricted as HELPER
 * when Layer 3 Helper Mode is toggled ON.
 */
class SessionRoleManager {
    private val _currentRole = MutableStateFlow(ActorRoles.OWNER)
    val currentRole: StateFlow<String> = _currentRole.asStateFlow()

    fun setRole(role: String) {
        _currentRole.value = if (role == ActorRoles.HELPER) ActorRoles.HELPER else ActorRoles.OWNER
    }

    fun lockToHelper() {
        _currentRole.value = ActorRoles.HELPER
    }

    fun unlockAsOwner() {
        _currentRole.value = ActorRoles.OWNER
    }
}
