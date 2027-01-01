package com.amed.clinic

import com.amed.clinic.domain.licensing.AntiTamperAndLicenseGuard
import com.amed.clinic.domain.licensing.DeviceIdProvider
import com.amed.clinic.domain.licensing.HmacLicenseVerifier
import com.amed.clinic.domain.licensing.KeyVerificationResult
import com.amed.clinic.domain.licensing.LicensePlan
import com.amed.clinic.domain.licensing.LicenseState
import com.amed.clinic.domain.licensing.TrialAntiResetCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LicensingTest {
    private val testSecret = "TEST_AMED_HMAC_SECRET_2026"

    @Test
    fun generatesReadableDeterministicDeviceId() {
        val id1 = DeviceIdProvider.formatDeviceIdFromRaw("abc123def456")
        val id2 = DeviceIdProvider.formatDeviceIdFromRaw("abc123def456")
        val id3 = DeviceIdProvider.formatDeviceIdFromRaw("xyz999uvw888")

        assertEquals(id1, id2)
        assertNotEquals(id1, id3)
        assertTrue(Regex("^AMD-[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{2}$").matches(id1))
    }

    @Test
    fun verifiesValidPlansAndRejectsTamperedOrWrongDevice() {
        val deviceA = DeviceIdProvider.formatDeviceIdFromRaw("device_a")
        val deviceB = DeviceIdProvider.formatDeviceIdFromRaw("device_b")
        val today = 20500L

        val key1Y = HmacLicenseVerifier.generateKey(deviceA, LicensePlan.ONE_YEAR, today + 365L, testSecret)
        val ok1Y = HmacLicenseVerifier.verifyKey(key1Y, deviceA, today, testSecret)
        assertTrue(ok1Y is KeyVerificationResult.Valid)
        ok1Y as KeyVerificationResult.Valid
        assertEquals(LicensePlan.ONE_YEAR, ok1Y.plan)

        val keyLT = HmacLicenseVerifier.generateKey(deviceA, LicensePlan.LIFETIME, 0L, testSecret)
        val okLT = HmacLicenseVerifier.verifyKey(keyLT, deviceA, today + 5000L, testSecret)
        assertTrue(okLT is KeyVerificationResult.Valid)

        // Wrong device rejected
        val wrongDevice = HmacLicenseVerifier.verifyKey(key1Y, deviceB, today, testSecret)
        assertTrue(wrongDevice is KeyVerificationResult.Invalid)

        // Expired key rejected
        val expiredKey = HmacLicenseVerifier.generateKey(deviceA, LicensePlan.ONE_MONTH, today - 1L, testSecret)
        assertTrue(HmacLicenseVerifier.verifyKey(expiredKey, deviceA, today, testSecret) is KeyVerificationResult.Invalid)

        // Tampered signature rejected
        val tampered = key1Y.dropLast(1) + if (key1Y.last() == 'A') 'B' else 'A'
        assertTrue(HmacLicenseVerifier.verifyKey(tampered, deviceA, today, testSecret) is KeyVerificationResult.Invalid)
    }

    @Test
    fun evaluatesTrialReadOnlyAndClockRollback() {
        val device = DeviceIdProvider.formatDeviceIdFromRaw("device_clock")
        val today = 20500L
        val nowMs = 1_760_000_000_000L

        val trialActive = AntiTamperAndLicenseGuard.evaluate(
            deviceId = device, nowMs = nowMs, todayEpochDay = today,
            trialStartEpochDay = today - 2L, trialDays = 15,
            lastSeenTimestampMs = nowMs - 60_000L, licenseKey = "", secret = testSecret
        )
        assertTrue(trialActive is LicenseState.Trial)
        assertTrue(trialActive.canWriteData)
        assertEquals(13, (trialActive as LicenseState.Trial).daysLeft)

        val expired = AntiTamperAndLicenseGuard.evaluate(
            deviceId = device, nowMs = nowMs, todayEpochDay = today,
            trialStartEpochDay = today - 15L, trialDays = 15,
            lastSeenTimestampMs = nowMs, licenseKey = "", secret = testSecret
        )
        assertTrue(expired is LicenseState.ReadOnlyExpired)
        assertFalse(expired.canWriteData)

        // 1-hour backward drift allowed
        val smallDrift = AntiTamperAndLicenseGuard.evaluate(
            deviceId = device, nowMs = nowMs - 3_600_000L, todayEpochDay = today,
            trialStartEpochDay = today, trialDays = 15,
            lastSeenTimestampMs = nowMs, licenseKey = "", secret = testSecret
        )
        assertTrue(smallDrift is LicenseState.Trial)

        // 3-hour backward jump triggers non-bricking fix-date screen
        val tampered = AntiTamperAndLicenseGuard.evaluate(
            deviceId = device, nowMs = nowMs - 3L * 3_600_000L, todayEpochDay = today,
            trialStartEpochDay = today, trialDays = 15,
            lastSeenTimestampMs = nowMs, licenseKey = "", secret = testSecret
        )
        assertTrue(tampered is LicenseState.ClockTampered)
        assertFalse(tampered.canWriteData)
    }

    @Test
    fun distinguishesExpiredPaidLicenseAndRenewalWarning() {
        val device = DeviceIdProvider.formatDeviceIdFromRaw("device_paid")
        val today = 20500L
        val nowMs = 1_760_000_000_000L

        // Expired paid key after trial ended -> License expired (not Trial expired)
        val expiredKey = HmacLicenseVerifier.generateKey(device, LicensePlan.ONE_MONTH, today - 1L, testSecret)
        val expiredState = AntiTamperAndLicenseGuard.evaluate(
            deviceId = device, nowMs = nowMs, todayEpochDay = today,
            trialStartEpochDay = today - 31L, trialDays = 15,
            lastSeenTimestampMs = nowMs, licenseKey = expiredKey, secret = testSecret
        )
        assertTrue(expiredState is LicenseState.ReadOnlyExpired)
        expiredState as LicenseState.ReadOnlyExpired
        assertTrue(expiredState.isLicenseExpired)
        assertTrue(expiredState.reasonMessage.startsWith("License expired"))
        assertEquals(
            "License expired. Renew to save new bills.",
            expiredState.writeBlockedMessage("save new bills")
        )

        // Trial expired (no key) -> Trial expired message
        val trialExpired = AntiTamperAndLicenseGuard.evaluate(
            deviceId = device, nowMs = nowMs, todayEpochDay = today,
            trialStartEpochDay = today - 15L, trialDays = 15,
            lastSeenTimestampMs = nowMs, licenseKey = "", secret = testSecret
        )
        assertTrue(trialExpired is LicenseState.ReadOnlyExpired)
        trialExpired as LicenseState.ReadOnlyExpired
        assertFalse(trialExpired.isLicenseExpired)
        assertTrue(trialExpired.reasonMessage.startsWith("Trial expired"))
        assertEquals(
            "Trial expired. Activate license to save new bills.",
            trialExpired.writeBlockedMessage("save new bills")
        )

        // Paid plan with 7 days left -> showRenewalBanner = true
        val soonKey = HmacLicenseVerifier.generateKey(device, LicensePlan.ONE_YEAR, today + 7L, testSecret)
        val soonState = AntiTamperAndLicenseGuard.evaluate(
            deviceId = device, nowMs = nowMs, todayEpochDay = today,
            trialStartEpochDay = today - 358L, trialDays = 15,
            lastSeenTimestampMs = nowMs, licenseKey = soonKey, secret = testSecret
        )
        assertTrue(soonState is LicenseState.Licensed)
        soonState as LicenseState.Licensed
        assertEquals(7, soonState.daysLeft)
        assertTrue(soonState.showRenewalBanner)

        // Paid plan with 8 days left -> showRenewalBanner = false
        val okKey = HmacLicenseVerifier.generateKey(device, LicensePlan.ONE_YEAR, today + 8L, testSecret)
        val okState = AntiTamperAndLicenseGuard.evaluate(
            deviceId = device, nowMs = nowMs, todayEpochDay = today,
            trialStartEpochDay = today - 357L, trialDays = 15,
            lastSeenTimestampMs = nowMs, licenseKey = okKey, secret = testSecret
        )
        assertTrue(okState is LicenseState.Licensed)
        okState as LicenseState.Licensed
        assertEquals(8, okState.daysLeft)
        assertFalse(okState.showRenewalBanner)

        // Lifetime plan -> never shows renewal banner
        val ltKey = HmacLicenseVerifier.generateKey(device, LicensePlan.LIFETIME, 0L, testSecret)
        val ltState = AntiTamperAndLicenseGuard.evaluate(
            deviceId = device, nowMs = nowMs, todayEpochDay = today,
            trialStartEpochDay = today - 500L, trialDays = 15,
            lastSeenTimestampMs = nowMs, licenseKey = ltKey, secret = testSecret
        )
        assertTrue(ltState is LicenseState.Licensed)
        ltState as LicenseState.Licensed
        assertNull(ltState.daysLeft)
        assertFalse(ltState.showRenewalBanner)
    }

    @Test
    fun preventsTrialResetAfterClearDataAndBackupRestore() {
        val device = DeviceIdProvider.formatDeviceIdFromRaw("device_restore")
        val today = 20520L
        val nowMs = 1_760_000_000_000L

        // Clear data sets currentTrialStartDay = today, but backup manifest has day - 18
        val fromManifest = TrialAntiResetCalculator.resolveEarliestTrialStartDay(
            currentTrialStartDay = today,
            manifestTrialStartDay = today - 18L,
            earliestRecordEpochDay = 0L,
            todayEpochDay = today
        )
        assertEquals(today - 18L, fromManifest)

        // Tampered manifest (0L), but genuine DB visit was created 20 days ago -> still caught
        val fromDb = TrialAntiResetCalculator.resolveEarliestTrialStartDay(
            currentTrialStartDay = today,
            manifestTrialStartDay = 0L,
            earliestRecordEpochDay = today - 20L,
            todayEpochDay = today
        )
        assertEquals(today - 20L, fromDb)

        // Evaluating with the ratcheted start day immediately locks trial into ReadOnlyExpired
        val lockedState = AntiTamperAndLicenseGuard.evaluate(
            deviceId = device, nowMs = nowMs, todayEpochDay = today,
            trialStartEpochDay = fromDb, trialDays = 15,
            lastSeenTimestampMs = nowMs, licenseKey = "", secret = testSecret
        )
        assertTrue(lockedState is LicenseState.ReadOnlyExpired)
        assertFalse(lockedState.canWriteData)

        // Brand-new user with no records and fresh manifest keeps full 15-day trial
        val fresh = TrialAntiResetCalculator.resolveEarliestTrialStartDay(
            currentTrialStartDay = today,
            manifestTrialStartDay = 0L,
            earliestRecordEpochDay = 0L,
            todayEpochDay = today
        )
        assertEquals(today, fresh)

        // Bogus future timestamp is ignored
        val ignoreFuture = TrialAntiResetCalculator.resolveEarliestTrialStartDay(
            currentTrialStartDay = today,
            manifestTrialStartDay = today + 30L,
            earliestRecordEpochDay = today + 5L,
            todayEpochDay = today
        )
        assertEquals(today, ignoreFuture)

        // Never pushes an already-older stored start date forward
        val keepOlder = TrialAntiResetCalculator.resolveEarliestTrialStartDay(
            currentTrialStartDay = today - 10L,
            manifestTrialStartDay = today - 2L,
            earliestRecordEpochDay = today - 3L,
            todayEpochDay = today
        )
        assertEquals(today - 10L, keepOlder)
    }

    @Test
    fun verifiesOfflineClockResetCode() {
        val deviceA = DeviceIdProvider.formatDeviceIdFromRaw("reset_a")
        val deviceB = DeviceIdProvider.formatDeviceIdFromRaw("reset_b")
        val resetCode = HmacLicenseVerifier.generateClockResetCode(deviceA, 20500L, testSecret)

        assertNotNull(HmacLicenseVerifier.verifyClockResetCode(resetCode, deviceA, testSecret))
        assertNull(HmacLicenseVerifier.verifyClockResetCode(resetCode, deviceB, testSecret))
    }
}
