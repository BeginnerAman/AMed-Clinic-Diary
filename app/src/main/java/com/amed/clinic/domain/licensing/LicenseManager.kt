package com.amed.clinic.domain.licensing

import android.content.Context
import com.amed.clinic.BuildConfig
import com.amed.clinic.core.format.DateFormatters
import com.amed.clinic.data.local.prefs.AppPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

class LicenseManager(
    context: Context,
    private val prefs: AppPrefs,
    private val earliestRecordDayProvider: (suspend () -> Long)? = null
) {
    private val appContext = context.applicationContext
    val deviceId: String by lazy { DeviceIdProvider.getDeviceId(appContext) }

    private val _state = MutableStateFlow<LicenseState>(
        LicenseState.Trial(deviceId = "AMD-INIT-00", daysLeft = BuildConfig.TRIAL_DAYS, showWarningBanner = false)
    )
    val state: StateFlow<LicenseState> = _state.asStateFlow()

    suspend fun refresh(): LicenseState {
        val nowMs = System.currentTimeMillis()
        val today = DateFormatters.todayEpochDay()
        val storedTrialStart = prefs.ensureTrialStartDay(today)
        val earliestDbDay = runCatching { earliestRecordDayProvider?.invoke() ?: 0L }.getOrDefault(0L)
        val effectiveTrialStart = TrialAntiResetCalculator.resolveEarliestTrialStartDay(
            currentTrialStartDay = storedTrialStart,
            earliestRecordEpochDay = earliestDbDay,
            todayEpochDay = today
        )
        if (effectiveTrialStart < storedTrialStart) {
            prefs.ratchetTrialStartDay(effectiveTrialStart)
        }
        val lp = prefs.licensePrefs.first()

        val evaluated = AntiTamperAndLicenseGuard.evaluate(
            deviceId = deviceId,
            nowMs = nowMs,
            todayEpochDay = today,
            trialStartEpochDay = effectiveTrialStart,
            trialDays = BuildConfig.TRIAL_DAYS,
            lastSeenTimestampMs = lp.lastSeenTimestampMs,
            licenseKey = lp.licenseKey,
            secret = BuildConfig.LICENSE_SECRET
        )

        // Only advance lastSeenTimestamp when clock is healthy.
        if (evaluated !is LicenseState.ClockTampered) {
            prefs.updateLastSeenTimestamp(nowMs)
        }

        _state.value = evaluated
        return evaluated
    }

    suspend fun activateKey(rawKey: String): KeyVerificationResult {
        val today = DateFormatters.todayEpochDay()
        val result = HmacLicenseVerifier.verifyKey(
            rawKey = rawKey,
            deviceId = deviceId,
            todayEpochDay = today,
            secret = BuildConfig.LICENSE_SECRET
        )
        if (result is KeyVerificationResult.Valid) {
            prefs.saveLicense(
                key = result.normalizedKey,
                planCode = result.plan.code,
                expiryEpochDay = result.expiryEpochDay
            )
            refresh()
        }
        return result
    }

    suspend fun applyClockResetCode(rawCode: String): Boolean {
        val verifiedDay = HmacLicenseVerifier.verifyClockResetCode(
            rawCode = rawCode,
            deviceId = deviceId,
            secret = BuildConfig.LICENSE_SECRET
        ) ?: return false

        prefs.forceResetLastSeenTimestamp(
            timestampMs = System.currentTimeMillis(),
            resetDayEpoch = verifiedDay
        )
        refresh()
        return true
    }

    fun canWriteData(): Boolean = _state.value.canWriteData

    fun writeBlockedMessage(action: String): String = _state.value.writeBlockedMessage(action)
}
