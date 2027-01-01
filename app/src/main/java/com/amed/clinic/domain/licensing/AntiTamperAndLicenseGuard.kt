package com.amed.clinic.domain.licensing

sealed interface LicenseState {
    val deviceId: String
    val canWriteData: Boolean

    fun writeBlockedMessage(action: String): String = when (this) {
        is ReadOnlyExpired -> if (isLicenseExpired) {
            "License expired. Renew to $action."
        } else {
            "Trial expired. Activate license to $action."
        }
        is ClockTampered -> "Please fix device date to $action."
        else -> "Activate license to $action."
    }

    data class Trial(
        override val deviceId: String,
        val daysLeft: Int,
        val showWarningBanner: Boolean
    ) : LicenseState {
        override val canWriteData: Boolean = true
    }

    data class Licensed(
        override val deviceId: String,
        val plan: LicensePlan,
        val expiryEpochDay: Long,
        val daysLeft: Int?,
        val showRenewalBanner: Boolean = false
    ) : LicenseState {
        override val canWriteData: Boolean = true
    }

    data class ReadOnlyExpired(
        override val deviceId: String,
        val reasonMessage: String,
        val isLicenseExpired: Boolean = false
    ) : LicenseState {
        override val canWriteData: Boolean = false
    }

    data class ClockTampered(
        override val deviceId: String,
        val lastSeenTimestampMs: Long,
        val currentTimestampMs: Long
    ) : LicenseState {
        override val canWriteData: Boolean = false
    }
}

/**
 * Pure Kotlin helper that prevents clearing app data + restoring an older backup
 * from resetting the 15-day trial window. Only ratchets backwards, never forwards.
 */
object TrialAntiResetCalculator {
    fun resolveEarliestTrialStartDay(
        currentTrialStartDay: Long,
        manifestTrialStartDay: Long = 0L,
        earliestRecordEpochDay: Long = 0L,
        todayEpochDay: Long
    ): Long {
        val candidates = listOf(currentTrialStartDay, manifestTrialStartDay, earliestRecordEpochDay)
            .filter { it > 0L && it <= todayEpochDay }
        return candidates.minOrNull() ?: todayEpochDay
    }
}

/**
 * Pure Kotlin evaluator for trial, active offline license, read-only fallback,
 * and non-bricking anti-date-tampering checks.
 */
object AntiTamperAndLicenseGuard {
    const val TWO_HOURS_MS = 2L * 60L * 60L * 1000L
    const val RENEWAL_WARNING_DAYS = 7

    fun evaluate(
        deviceId: String,
        nowMs: Long,
        todayEpochDay: Long,
        trialStartEpochDay: Long,
        trialDays: Int,
        lastSeenTimestampMs: Long,
        licenseKey: String,
        secret: String
    ): LicenseState {
        // 1. Non-bricking clock rollback guard (2-hour tolerance for DST/timezone tweaks).
        if (lastSeenTimestampMs > 0L && nowMs < lastSeenTimestampMs - TWO_HOURS_MS) {
            return LicenseState.ClockTampered(
                deviceId = deviceId,
                lastSeenTimestampMs = lastSeenTimestampMs,
                currentTimestampMs = nowMs
            )
        }

        // 2. Verify stored offline license key if present.
        var paidLicenseExpired = false
        if (licenseKey.isNotBlank() && secret.isNotBlank()) {
            when (val verified = HmacLicenseVerifier.verifyKey(licenseKey, deviceId, todayEpochDay, secret)) {
                is KeyVerificationResult.Valid -> {
                    val daysLeft = if (verified.plan == LicensePlan.LIFETIME) {
                        null
                    } else {
                        (verified.expiryEpochDay - todayEpochDay).toInt().coerceAtLeast(0)
                    }
                    return LicenseState.Licensed(
                        deviceId = deviceId,
                        plan = verified.plan,
                        expiryEpochDay = verified.expiryEpochDay,
                        daysLeft = daysLeft,
                        showRenewalBanner = daysLeft != null && daysLeft <= RENEWAL_WARNING_DAYS
                    )
                }
                is KeyVerificationResult.Invalid -> {
                    if (verified.reason == KeyInvalidReason.EXPIRED) {
                        paidLicenseExpired = true
                    }
                }
            }
        }

        // 3. Evaluate trial window.
        val safeStart = if (trialStartEpochDay > 0L) trialStartEpochDay else todayEpochDay
        val elapsedDays = (todayEpochDay - safeStart).coerceAtLeast(0L)
        val remainingDays = (trialDays - elapsedDays.toInt()).coerceAtLeast(0)

        return if (remainingDays > 0) {
            LicenseState.Trial(
                deviceId = deviceId,
                daysLeft = remainingDays,
                showWarningBanner = remainingDays <= 3
            )
        } else if (paidLicenseExpired) {
            LicenseState.ReadOnlyExpired(
                deviceId = deviceId,
                reasonMessage = "License expired. Renew to continue saving (your data is safe).",
                isLicenseExpired = true
            )
        } else {
            LicenseState.ReadOnlyExpired(
                deviceId = deviceId,
                reasonMessage = "Trial expired. Read-only mode active (your data is safe).",
                isLicenseExpired = false
            )
        }
    }
}
