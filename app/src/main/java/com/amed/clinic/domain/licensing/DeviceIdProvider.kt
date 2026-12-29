package com.amed.clinic.domain.licensing

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import java.security.MessageDigest

/**
 * Derives a clean, readable hardware-bound Device ID (`AMD-XXXX-XX`)
 * from `Settings.Secure.ANDROID_ID` using an unambiguous alphabet.
 */
object DeviceIdProvider {
    internal const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val APP_SALT = "AMED_CLINIC_DIARY_DEVICE_V1"

    @SuppressLint("HardwareIds")
    fun getDeviceId(context: Context): String {
        val raw = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty().trim()
        val safeSeed = raw.ifEmpty { "FALLBACK_${android.os.Build.MODEL}_${android.os.Build.BRAND}" }
        return formatDeviceIdFromRaw(safeSeed)
    }

    fun formatDeviceIdFromRaw(rawId: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$APP_SALT|${rawId.trim()}".toByteArray(Charsets.UTF_8))
        val chars = CharArray(6) { idx ->
            val unsignedByte = digest[idx].toInt() and 0xFF
            ALPHABET[unsignedByte % ALPHABET.length]
        }
        val part1 = String(chars, 0, 4)
        val part2 = String(chars, 4, 2)
        return "AMD-$part1-$part2"
    }
}
