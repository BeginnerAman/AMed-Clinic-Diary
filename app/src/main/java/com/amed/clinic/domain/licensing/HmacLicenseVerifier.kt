package com.amed.clinic.domain.licensing

import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

enum class LicensePlan(val code: String, val label: String, val durationDays: Long) {
    ONE_MONTH("1M", "1 Month", 30L),
    SIX_MONTHS("6M", "6 Months", 180L),
    ONE_YEAR("1Y", "1 Year", 365L),
    LIFETIME("LT", "Lifetime", 0L);

    companion object {
        fun fromCode(code: String): LicensePlan? = entries.firstOrNull { it.code == code.uppercase() }
    }
}

enum class KeyInvalidReason {
    NOT_CONFIGURED,
    INVALID_FORMAT,
    WRONG_DEVICE,
    EXPIRED
}

sealed interface KeyVerificationResult {
    data class Valid(
        val plan: LicensePlan,
        val expiryEpochDay: Long,
        val normalizedKey: String
    ) : KeyVerificationResult

    data class Invalid(
        val message: String,
        val reason: KeyInvalidReason = KeyInvalidReason.INVALID_FORMAT
    ) : KeyVerificationResult
}

/**
 * Pure Kotlin offline HMAC-SHA256 license key & clock-reset verifier.
 * Mirrored 1:1 in the standalone dev-only HTML/JS KeyGen tool (Phase 10).
 *
 * Key format: `<PLAN>-<EXPIRY_B36>-<SIG8>`
 *   - Payload signed: `<DEVICE_ID>|<PLAN>|<EXPIRY_EPOCH_DAY>`
 *   - For Lifetime (`LT`), `EXPIRY_EPOCH_DAY` is `99999`.
 *
 * Clock reset code format: `RST-<DAY_B36>-<SIG6>`
 *   - Payload signed: `RESET|<DEVICE_ID>|<RESET_EPOCH_DAY>`
 */
object HmacLicenseVerifier {
    const val LIFETIME_EXPIRY_EPOCH_DAY = 99999L
    private const val ALPHABET = DeviceIdProvider.ALPHABET
    private const val HMAC_ALGO = "HmacSHA256"

    fun generateKey(
        deviceId: String,
        plan: LicensePlan,
        expiryEpochDay: Long,
        secret: String
    ): String {
        val cleanDevice = deviceId.trim().uppercase()
        val effectiveExpiry = if (plan == LicensePlan.LIFETIME) LIFETIME_EXPIRY_EPOCH_DAY else expiryEpochDay
        val expiryToken = effectiveExpiry.toString(36).uppercase()
        val payload = "$cleanDevice|${plan.code}|$effectiveExpiry"
        val sig = computeCode(payload, secret, length = 8)
        return "${plan.code}-$expiryToken-$sig"
    }

    fun verifyKey(
        rawKey: String,
        deviceId: String,
        todayEpochDay: Long,
        secret: String
    ): KeyVerificationResult {
        if (secret.isBlank()) {
            return KeyVerificationResult.Invalid(
                "License service is not configured in this build.",
                KeyInvalidReason.NOT_CONFIGURED
            )
        }

        val normalized = rawKey.trim().uppercase().replace(" ", "")
        val parts = normalized.split('-')
        if (parts.size != 3) {
            return KeyVerificationResult.Invalid(
                "Invalid format. Expected: 1Y-XXXX-XXXXXXXX",
                KeyInvalidReason.INVALID_FORMAT
            )
        }

        val plan = LicensePlan.fromCode(parts[0])
            ?: return KeyVerificationResult.Invalid(
                "Invalid license plan.",
                KeyInvalidReason.INVALID_FORMAT
            )

        val expiryEpochDay = parts[1].toLongOrNull(36)
            ?: return KeyVerificationResult.Invalid(
                "Invalid license validity date.",
                KeyInvalidReason.INVALID_FORMAT
            )

        val providedSig = parts[2]
        if (providedSig.length != 8) {
            return KeyVerificationResult.Invalid(
                "Incomplete or invalid license key.",
                KeyInvalidReason.INVALID_FORMAT
            )
        }

        val cleanDevice = deviceId.trim().uppercase()
        val effectiveExpiry = if (plan == LicensePlan.LIFETIME) LIFETIME_EXPIRY_EPOCH_DAY else expiryEpochDay
        val expectedSig = computeCode("$cleanDevice|${plan.code}|$effectiveExpiry", secret, length = 8)

        if (!constantTimeEquals(providedSig, expectedSig)) {
            return KeyVerificationResult.Invalid(
                "This key is not valid for this Device ID.",
                KeyInvalidReason.WRONG_DEVICE
            )
        }

        if (plan != LicensePlan.LIFETIME && expiryEpochDay < todayEpochDay) {
            return KeyVerificationResult.Invalid(
                "This license key has expired.",
                KeyInvalidReason.EXPIRED
            )
        }

        return KeyVerificationResult.Valid(
            plan = plan,
            expiryEpochDay = effectiveExpiry,
            normalizedKey = normalized
        )
    }

    fun generateClockResetCode(
        deviceId: String,
        resetEpochDay: Long,
        secret: String
    ): String {
        val cleanDevice = deviceId.trim().uppercase()
        val dayToken = resetEpochDay.toString(36).uppercase()
        val sig = computeCode("RESET|$cleanDevice|$resetEpochDay", secret, length = 6)
        return "RST-$dayToken-$sig"
    }

    fun verifyClockResetCode(
        rawCode: String,
        deviceId: String,
        secret: String
    ): Long? {
        if (secret.isBlank()) return null
        val normalized = rawCode.trim().uppercase().replace(" ", "")
        val parts = normalized.split('-')
        if (parts.size != 3 || parts[0] != "RST") return null
        val dayEpoch = parts[1].toLongOrNull(36) ?: return null
        val providedSig = parts[2]
        if (providedSig.length != 6) return null
        val expectedSig = computeCode("RESET|${deviceId.trim().uppercase()}|$dayEpoch", secret, length = 6)
        return if (constantTimeEquals(providedSig, expectedSig)) dayEpoch else null
    }

    internal fun computeCode(payload: String, secret: String, length: Int): String {
        val mac = Mac.getInstance(HMAC_ALGO)
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), HMAC_ALGO))
        val digest = mac.doFinal(payload.toByteArray(Charsets.UTF_8))
        return buildString(length) {
            for (i in 0 until length) {
                val b = digest[i % digest.size].toInt() and 0xFF
                append(ALPHABET[b % ALPHABET.length])
            }
        }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        return MessageDigest.isEqual(
            a.toByteArray(Charsets.UTF_8),
            b.toByteArray(Charsets.UTF_8)
        )
    }
}
