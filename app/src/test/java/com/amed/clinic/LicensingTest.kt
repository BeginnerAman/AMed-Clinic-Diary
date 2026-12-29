package com.amed.clinic

import com.amed.clinic.domain.licensing.AntiTamperAndLicenseGuard
import com.amed.clinic.domain.licensing.DeviceIdProvider
import com.amed.clinic.domain.licensing.HmacLicenseVerifier
import com.amed.clinic.domain.licensing.KeyVerificationResult
import com.amed.clinic.domain.licensing.LicensePlan
import com.amed.clinic.domain.licensing.LicenseState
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
    fun verifiesOfflineClockResetCode() {
        val deviceA = DeviceIdProvider.formatDeviceIdFromRaw("reset_a")
        val deviceB = DeviceIdProvider.formatDeviceIdFromRaw("reset_b")
        val resetCode = HmacLicenseVerifier.generateClockResetCode(deviceA, 20500L, testSecret)

        assertNotNull(HmacLicenseVerifier.verifyClockResetCode(resetCode, deviceA, testSecret))
        assertNull(HmacLicenseVerifier.verifyClockResetCode(resetCode, deviceB, testSecret))
    }
}
