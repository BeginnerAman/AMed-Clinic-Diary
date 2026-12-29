package com.amed.clinic.core.crash

import android.content.Context
import android.os.Build
import com.amed.clinic.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Offline local crash logger. Captures uncaught exceptions into a compact
 * text file (< 8 KB) so the doctor can share it in 1 tap on WhatsApp.
 */
object LocalCrashLogger {
    private const val DIR_NAME = "crash_logs"
    private const val FILE_NAME = "last_crash.txt"
    private const val MAX_TRACE_CHARS = 6000

    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()

        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                writeCrash(appContext, thread.name, throwable)
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }

    private fun crashFile(context: Context): File {
        val dir = File(context.filesDir, DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return File(dir, FILE_NAME)
    }

    private fun writeCrash(context: Context, threadName: String, throwable: Throwable) {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val stack = sw.toString().take(MAX_TRACE_CHARS)
        val ts = SimpleDateFormat("dd MMM yyyy, hh:mm:ss a", Locale.ENGLISH).format(Date())

        val report = buildString {
            appendLine("AMed - Clinic Diary Crash Report")
            appendLine("Time: $ts")
            appendLine("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("Thread: $threadName")
            appendLine("---")
            append(stack)
        }

        crashFile(context).writeText(report, Charsets.UTF_8)
    }

    fun hasPendingCrash(context: Context): Boolean {
        return runCatching {
            val file = crashFile(context)
            file.exists() && file.length() > 0L
        }.getOrDefault(false)
    }

    fun readCrashReport(context: Context): String? {
        return runCatching {
            val file = crashFile(context)
            if (file.exists()) file.readText(Charsets.UTF_8) else null
        }.getOrNull()
    }

    fun clearCrashReport(context: Context) {
        runCatching {
            val file = crashFile(context)
            if (file.exists()) file.delete()
        }
    }
}
