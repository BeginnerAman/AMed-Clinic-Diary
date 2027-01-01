package com.amed.clinic.data.local.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.amedDataStore: DataStore<Preferences> by preferencesDataStore(name = "amed_prefs")

data class ClinicProfile(
    val clinicName: String = "",
    val doctorName: String = "",
    val clinicPhone: String = "",
    val clinicAddress: String = ""
)

data class FeatureToggles(
    val helperModeEnabled: Boolean = false,
    val wholesalerEnabled: Boolean = false,
    val expenseLogEnabled: Boolean = false,
    val batchExpiryVisible: Boolean = false
)

data class LicensePrefs(
    val trialStartEpochDay: Long = 0L,
    val lastSeenTimestampMs: Long = 0L,
    val licenseKey: String = "",
    val licensePlan: String = "",
    val licenseExpiryEpochDay: Long = 0L,
    val lastResetDayEpoch: Long = 0L
)

class AppPrefs(private val context: Context) {

    private val store: DataStore<Preferences> = context.amedDataStore

    // Clinic Profile
    val clinicProfile: Flow<ClinicProfile> = store.data.map { p ->
        ClinicProfile(
            clinicName = p[KEY_CLINIC_NAME].orEmpty(),
            doctorName = p[KEY_DOCTOR_NAME].orEmpty(),
            clinicPhone = p[KEY_CLINIC_PHONE].orEmpty(),
            clinicAddress = p[KEY_CLINIC_ADDRESS].orEmpty()
        )
    }

    suspend fun saveClinicProfile(profile: ClinicProfile) {
        store.edit { p ->
            p[KEY_CLINIC_NAME] = profile.clinicName.trim()
            p[KEY_DOCTOR_NAME] = profile.doctorName.trim()
            p[KEY_CLINIC_PHONE] = profile.clinicPhone.trim()
            p[KEY_CLINIC_ADDRESS] = profile.clinicAddress.trim()
        }
    }

    // Layer 3 Toggles (strictly default OFF)
    val featureToggles: Flow<FeatureToggles> = store.data.map { p ->
        FeatureToggles(
            helperModeEnabled = p[KEY_HELPER_MODE] ?: false,
            wholesalerEnabled = p[KEY_WHOLESALER_ENABLED] ?: false,
            expenseLogEnabled = p[KEY_EXPENSE_LOG_ENABLED] ?: false,
            batchExpiryVisible = p[KEY_BATCH_EXPIRY_VISIBLE] ?: false
        )
    }

    suspend fun setHelperMode(enabled: Boolean) {
        store.edit { it[KEY_HELPER_MODE] = enabled }
    }

    suspend fun setWholesalerEnabled(enabled: Boolean) {
        store.edit { it[KEY_WHOLESALER_ENABLED] = enabled }
    }

    suspend fun setExpenseLogEnabled(enabled: Boolean) {
        store.edit { it[KEY_EXPENSE_LOG_ENABLED] = enabled }
    }

    suspend fun setBatchExpiryVisible(enabled: Boolean) {
        store.edit { it[KEY_BATCH_EXPIRY_VISIBLE] = enabled }
    }

    // Owner PIN (stored as salted PBKDF2 hash, never plaintext)
    suspend fun saveOwnerPinHash(hashBase64: String, saltBase64: String) {
        store.edit { p ->
            p[KEY_OWNER_PIN_HASH] = hashBase64
            p[KEY_OWNER_PIN_SALT] = saltBase64
        }
    }

    suspend fun getOwnerPinHashPair(): Pair<String, String>? {
        val p = store.data.first()
        val hash = p[KEY_OWNER_PIN_HASH].orEmpty()
        val salt = p[KEY_OWNER_PIN_SALT].orEmpty()
        return if (hash.isNotEmpty() && salt.isNotEmpty()) hash to salt else null
    }

    suspend fun clearOwnerPin() {
        store.edit { p ->
            p.remove(KEY_OWNER_PIN_HASH)
            p.remove(KEY_OWNER_PIN_SALT)
        }
    }

    // Seed flag
    suspend fun isSeedCompleted(): Boolean {
        return store.data.first()[KEY_SEED_COMPLETED] ?: false
    }

    suspend fun markSeedCompleted() {
        store.edit { it[KEY_SEED_COMPLETED] = true }
    }

    // Licensing meta
    val licensePrefs: Flow<LicensePrefs> = store.data.map { p ->
        LicensePrefs(
            trialStartEpochDay = p[KEY_TRIAL_START_DAY] ?: 0L,
            lastSeenTimestampMs = p[KEY_LAST_SEEN_MS] ?: 0L,
            licenseKey = p[KEY_LICENSE_KEY].orEmpty(),
            licensePlan = p[KEY_LICENSE_PLAN].orEmpty(),
            licenseExpiryEpochDay = p[KEY_LICENSE_EXPIRY_DAY] ?: 0L,
            lastResetDayEpoch = p[KEY_LAST_RESET_DAY] ?: 0L
        )
    }

    suspend fun ensureTrialStartDay(todayEpochDay: Long): Long {
        var result = todayEpochDay
        store.edit { p ->
            val existing = p[KEY_TRIAL_START_DAY] ?: 0L
            if (existing == 0L) {
                p[KEY_TRIAL_START_DAY] = todayEpochDay
                result = todayEpochDay
            } else {
                result = existing
            }
        }
        return result
    }

    /**
     * Ratchets `trial_start_epoch_day` backwards when an older genuine record or backup
     * manifest is detected. Never pushes the trial start date forward.
     */
    suspend fun ratchetTrialStartDay(candidateEpochDay: Long): Long {
        var result = candidateEpochDay
        store.edit { p ->
            val existing = p[KEY_TRIAL_START_DAY] ?: 0L
            result = when {
                candidateEpochDay <= 0L -> existing
                existing == 0L || candidateEpochDay < existing -> {
                    p[KEY_TRIAL_START_DAY] = candidateEpochDay
                    candidateEpochDay
                }
                else -> existing
            }
        }
        return result
    }

    suspend fun updateLastSeenTimestamp(timestampMs: Long) {
        store.edit { p ->
            val prev = p[KEY_LAST_SEEN_MS] ?: 0L
            if (timestampMs > prev) {
                p[KEY_LAST_SEEN_MS] = timestampMs
            }
        }
    }

    suspend fun forceResetLastSeenTimestamp(timestampMs: Long, resetDayEpoch: Long) {
        store.edit { p ->
            p[KEY_LAST_SEEN_MS] = timestampMs
            p[KEY_LAST_RESET_DAY] = resetDayEpoch
        }
    }

    suspend fun saveLicense(key: String, planCode: String, expiryEpochDay: Long) {
        store.edit { p ->
            p[KEY_LICENSE_KEY] = key
            p[KEY_LICENSE_PLAN] = planCode
            p[KEY_LICENSE_EXPIRY_DAY] = expiryEpochDay
        }
    }

    // Backup & Update meta
    val safBackupTreeUri: Flow<String?> = store.data.map { it[KEY_SAF_BACKUP_URI] }
    val lastInternalBackupMs: Flow<Long> = store.data.map { it[KEY_LAST_INTERNAL_BACKUP_MS] ?: 0L }
    val lastExternalBackupMs: Flow<Long> = store.data.map { it[KEY_LAST_EXTERNAL_BACKUP_MS] ?: 0L }
    val backupReminderDismissedUntilMs: Flow<Long> = store.data.map { it[KEY_BACKUP_REMINDER_DISMISSED_UNTIL_MS] ?: 0L }

    suspend fun saveSafBackupTreeUri(uriString: String?) {
        store.edit { p ->
            if (uriString.isNullOrBlank()) p.remove(KEY_SAF_BACKUP_URI) else p[KEY_SAF_BACKUP_URI] = uriString
        }
    }

    suspend fun setLastInternalBackupMs(ms: Long) {
        store.edit { it[KEY_LAST_INTERNAL_BACKUP_MS] = ms }
    }

    suspend fun setLastExternalBackupMs(ms: Long) {
        store.edit {
            it[KEY_LAST_EXTERNAL_BACKUP_MS] = ms
            it[KEY_BACKUP_REMINDER_DISMISSED_UNTIL_MS] = 0L
        }
    }

    suspend fun snoozeBackupReminder(untilMs: Long) {
        store.edit { it[KEY_BACKUP_REMINDER_DISMISSED_UNTIL_MS] = untilMs }
    }

    suspend fun getLastUpdateCheckEpochDay(): Long {
        return store.data.first()[KEY_LAST_UPDATE_CHECK_DAY] ?: 0L
    }

    suspend fun setLastUpdateCheckEpochDay(day: Long) {
        store.edit { it[KEY_LAST_UPDATE_CHECK_DAY] = day }
    }

    suspend fun getSkippedUpdateVersionCode(): Int {
        return store.data.first()[KEY_SKIPPED_UPDATE_VERSION] ?: 0
    }

    suspend fun setSkippedUpdateVersionCode(versionCode: Int) {
        store.edit { it[KEY_SKIPPED_UPDATE_VERSION] = versionCode }
    }

    suspend fun getCachedUpdateJson(): String? {
        return store.data.first()[KEY_CACHED_UPDATE_JSON]
    }

    suspend fun saveCachedUpdateJson(json: String?) {
        store.edit { p ->
            if (json.isNullOrBlank()) p.remove(KEY_CACHED_UPDATE_JSON) else p[KEY_CACHED_UPDATE_JSON] = json
        }
    }

    suspend fun getUpdateDismissedEpochDay(): Long {
        return store.data.first()[KEY_UPDATE_DISMISSED_DAY] ?: 0L
    }

    suspend fun setUpdateDismissedEpochDay(day: Long) {
        store.edit { it[KEY_UPDATE_DISMISSED_DAY] = day }
    }

    suspend fun getLastUpdateCheckMs(): Long {
        return store.data.first()[KEY_LAST_UPDATE_CHECK_MS] ?: 0L
    }

    suspend fun setLastUpdateCheckMs(ms: Long) {
        store.edit { it[KEY_LAST_UPDATE_CHECK_MS] = ms }
    }

    suspend fun getDismissedUpdateVersionCode(): Int {
        return store.data.first()[KEY_DISMISSED_UPDATE_VERSION_CODE] ?: 0
    }

    suspend fun setDismissedUpdateVersionCode(versionCode: Int) {
        store.edit { it[KEY_DISMISSED_UPDATE_VERSION_CODE] = versionCode }
    }

    companion object {
        private val KEY_CLINIC_NAME = stringPreferencesKey("clinic_name")
        private val KEY_DOCTOR_NAME = stringPreferencesKey("doctor_name")
        private val KEY_CLINIC_PHONE = stringPreferencesKey("clinic_phone")
        private val KEY_CLINIC_ADDRESS = stringPreferencesKey("clinic_address")

        private val KEY_HELPER_MODE = booleanPreferencesKey("helper_mode_enabled")
        private val KEY_WHOLESALER_ENABLED = booleanPreferencesKey("wholesaler_enabled")
        private val KEY_EXPENSE_LOG_ENABLED = booleanPreferencesKey("expense_log_enabled")
        private val KEY_BATCH_EXPIRY_VISIBLE = booleanPreferencesKey("batch_expiry_visible")

        private val KEY_OWNER_PIN_HASH = stringPreferencesKey("owner_pin_hash")
        private val KEY_OWNER_PIN_SALT = stringPreferencesKey("owner_pin_salt")

        private val KEY_SEED_COMPLETED = booleanPreferencesKey("seed_completed")

        private val KEY_TRIAL_START_DAY = longPreferencesKey("trial_start_epoch_day")
        private val KEY_LAST_SEEN_MS = longPreferencesKey("last_seen_timestamp_ms")
        private val KEY_LICENSE_KEY = stringPreferencesKey("license_key")
        private val KEY_LICENSE_PLAN = stringPreferencesKey("license_plan")
        private val KEY_LICENSE_EXPIRY_DAY = longPreferencesKey("license_expiry_epoch_day")
        private val KEY_LAST_RESET_DAY = longPreferencesKey("last_reset_day_epoch")

        private val KEY_SAF_BACKUP_URI = stringPreferencesKey("saf_backup_tree_uri")
        private val KEY_LAST_INTERNAL_BACKUP_MS = longPreferencesKey("last_internal_backup_ms")
        private val KEY_LAST_EXTERNAL_BACKUP_MS = longPreferencesKey("last_external_backup_ms")
        private val KEY_BACKUP_REMINDER_DISMISSED_UNTIL_MS = longPreferencesKey("backup_reminder_dismissed_until_ms")

        private val KEY_LAST_UPDATE_CHECK_DAY = longPreferencesKey("last_update_check_epoch_day")
        private val KEY_SKIPPED_UPDATE_VERSION = intPreferencesKey("skipped_update_version_code")
        private val KEY_CACHED_UPDATE_JSON = stringPreferencesKey("cached_update_json")
        private val KEY_UPDATE_DISMISSED_DAY = longPreferencesKey("update_dismissed_epoch_day")
        private val KEY_LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")
        private val KEY_DISMISSED_UPDATE_VERSION_CODE = intPreferencesKey("dismissed_update_version_code")
    }
}
