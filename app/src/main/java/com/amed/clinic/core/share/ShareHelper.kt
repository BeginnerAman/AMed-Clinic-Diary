package com.amed.clinic.core.share

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.amed.clinic.BuildConfig
import java.net.URLEncoder

/**
 * Safe WhatsApp / SMS / Share dispatcher.
 * Developer support phone number comes strictly from BuildConfig (GitHub Secret)
 * and is NEVER rendered visibly anywhere inside the app UI.
 */
object ShareHelper {
    private val WA_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")

    private fun findInstalledWhatsApp(context: Context): String? {
        val pm = context.packageManager
        for (pkg in WA_PACKAGES) {
            val installed = runCatching {
                pm.getPackageInfo(pkg, 0)
                true
            }.getOrDefault(false)
            if (installed) return pkg
        }
        return null
    }

    private fun normalizeIndianPhoneForWa(rawPhone: String): String {
        val digits = rawPhone.filter { it.isDigit() }
        return when {
            digits.length == 10 -> "91$digits"
            digits.startsWith("0") && digits.length == 11 -> "91${digits.drop(1)}"
            else -> digits
        }
    }

    private fun launchSupportWhatsApp(
        context: Context,
        message: String,
        chooserTitle: String
    ) {
        val rawSupport = BuildConfig.SUPPORT_WA_NUMBER.trim()
        val waPkg = findInstalledWhatsApp(context)

        val launched = when {
            waPkg == null -> false
            rawSupport.startsWith("http://") || rawSupport.startsWith("https://") -> {
                val sep = if (rawSupport.contains("?")) "&" else "?"
                val encoded = URLEncoder.encode(message, "UTF-8")
                launchWhatsAppUrl(context, waPkg, "$rawSupport${sep}text=$encoded")
                    || launchWhatsAppText(context, waPkg, message)
            }
            rawSupport.startsWith("@") || rawSupport.any { it.isLetter() } -> {
                val handle = rawSupport.removePrefix("@").trim()
                val encoded = URLEncoder.encode(message, "UTF-8")
                val handleUrl = "https://wa.me/@$handle?text=$encoded"
                launchWhatsAppUrl(context, waPkg, handleUrl)
                    || launchWhatsAppText(context, waPkg, message)
            }
            rawSupport.isNotEmpty() -> {
                val digits = normalizeIndianPhoneForWa(rawSupport)
                if (digits.isNotEmpty()) {
                    launchDirectWhatsApp(context, waPkg, digits, message)
                        || launchWhatsAppText(context, waPkg, message)
                } else {
                    launchWhatsAppText(context, waPkg, message)
                }
            }
            else -> launchWhatsAppText(context, waPkg, message)
        }

        if (!launched) {
            shareGenericText(context, chooserTitle, message)
        }
    }

    /**
     * Opens pre-filled WhatsApp activation message containing Device ID.
     * Developer phone/username is NEVER shown visibly to the user.
     */
    fun openLicenseActivationWhatsApp(
        context: Context,
        deviceId: String,
        clinicName: String
    ) {
        val clinicPart = if (clinicName.isNotBlank()) "\nClinic: $clinicName" else ""
        val message = "Namaste, mujhe AMed - Clinic Diary activate karwana hai.\nDevice ID: $deviceId$clinicPart"
        launchSupportWhatsApp(context, message, "AMed Activation Request")
    }

    fun shareCrashReport(context: Context, report: String) {
        val trimmed = report.take(3500)
        launchSupportWhatsApp(context, trimmed, "AMed Crash Report")
    }

    /**
     * Shares a Parchi/Bill/Reminder to a patient via WhatsApp, falling back to SMS or Share Sheet.
     */
    fun shareToPatient(
        context: Context,
        phone: String?,
        message: String,
        chooserTitle: String = "Parchi Bhejein"
    ) {
        val waPkg = findInstalledWhatsApp(context)
        val cleanPhone = phone?.filter { it.isDigit() }.orEmpty()

        val waLaunched = if (waPkg != null) {
            if (cleanPhone.length >= 10) {
                launchDirectWhatsApp(context, waPkg, normalizeIndianPhoneForWa(cleanPhone), message)
            } else {
                launchWhatsAppText(context, waPkg, message)
            }
        } else {
            false
        }

        if (waLaunched) return

        // Fallback to SMS when patient phone exists and WhatsApp isn't available.
        if (cleanPhone.length >= 10) {
            val smsLaunched = runCatching {
                val intent = Intent(Intent.ACTION_SENDTO).apply {
                    data = Uri.parse("smsto:$cleanPhone")
                    putExtra("sms_body", message)
                }
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (smsLaunched) return
        }

        Toast.makeText(context, "WhatsApp nahi mila - Share se bhejein", Toast.LENGTH_SHORT).show()
        shareGenericText(context, chooserTitle, message)
    }

    fun shareGenericText(context: Context, title: String, text: String) {
        runCatching {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(Intent.createChooser(sendIntent, title))
        }.onFailure {
            Toast.makeText(context, "Share karne ke liye koi app nahi mila.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun launchWhatsAppUrl(
        context: Context,
        waPackage: String,
        url: String
    ): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            setPackage(waPackage)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    private fun launchDirectWhatsApp(
        context: Context,
        waPackage: String,
        waPhoneDigits: String,
        message: String
    ): Boolean = runCatching {
        val encoded = URLEncoder.encode(message, "UTF-8")
        val uri = Uri.parse("https://api.whatsapp.com/send?phone=$waPhoneDigits&text=$encoded")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage(waPackage)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    private fun launchWhatsAppText(
        context: Context,
        waPackage: String,
        message: String
    ): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            setPackage(waPackage)
            putExtra(Intent.EXTRA_TEXT, message)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}
