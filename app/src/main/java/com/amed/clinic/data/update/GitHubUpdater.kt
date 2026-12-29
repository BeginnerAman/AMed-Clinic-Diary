package com.amed.clinic.data.update

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.amed.clinic.BuildConfig
import com.amed.clinic.core.format.DateFormatters
import com.amed.clinic.data.local.prefs.AppPrefs
import com.amed.clinic.domain.model.AppResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

@Serializable
data class RemoteVersionInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sha256: String = "",
    val minSupportedCode: Int = 1,
    val changelog: String = ""
)

class GitHubUpdater(
    context: Context,
    private val prefs: AppPrefs
) {
    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true }

    private fun isOnline(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /**
     * Checks GitHub `version.json` at most once per calendar day when online.
     * Skips silently if offline or UPDATE_VERSION_JSON_URL is not configured yet.
     */
    suspend fun checkForUpdate(forceManual: Boolean = false): RemoteVersionInfo? = withContext(Dispatchers.IO) {
        val urlStr = BuildConfig.UPDATE_VERSION_JSON_URL.trim()
        if (urlStr.isEmpty()) return@withContext null
        if (!isOnline()) return@withContext null

        val today = DateFormatters.todayEpochDay()
        if (!forceManual && prefs.getLastUpdateCheckEpochDay() == today) {
            return@withContext null
        }

        runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                requestMethod = "GET"
            }
            conn.useDisconnect {
                if (it.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
                val body = it.inputStream.bufferedReader(Charsets.UTF_8).use { r -> r.readText() }
                prefs.setLastUpdateCheckEpochDay(today)
                val info = json.decodeFromString<RemoteVersionInfo>(body)
                if (info.versionCode > BuildConfig.VERSION_CODE) info else null
            }
        }.getOrNull()
    }

    suspend fun downloadAndVerifyApk(info: RemoteVersionInfo): AppResult<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(appContext.cacheDir, "updates").apply { mkdirs() }
            val outFile = File(updatesDir, "AMed-${info.versionName}.apk")

            val conn = (URL(info.apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
            }
            conn.useDisconnect {
                if (it.responseCode !in 200..299) {
                    throw IllegalStateException("Download fail hua (HTTP ${it.responseCode}).")
                }
                it.inputStream.use { input ->
                    outFile.outputStream().use { output -> input.copyTo(output) }
                }
            }

            if (info.sha256.isNotBlank()) {
                val digest = MessageDigest.getInstance("SHA-256")
                outFile.inputStream().use { input ->
                    val buf = ByteArray(8192)
                    var read = input.read(buf)
                    while (read != -1) {
                        digest.update(buf, 0, read)
                        read = input.read(buf)
                    }
                }
                val hex = digest.digest().joinToString("") { "%02x".format(it) }
                if (!hex.equals(info.sha256.trim(), ignoreCase = true)) {
                    outFile.delete()
                    throw SecurityException("APK checksum match nahi hua - download roka gaya.")
                }
            }

            outFile
        }.fold(
            onSuccess = { AppResult.Success(it) },
            onFailure = { AppResult.Error(it.message ?: "Update download fail hua.", it) }
        )
    }

    fun canInstallUnknownApps(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            appContext.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
                context.startActivity(intent)
            }
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    private inline fun <T> HttpURLConnection.useDisconnect(block: (HttpURLConnection) -> T): T {
        return try {
            block(this)
        } finally {
            disconnect()
        }
    }
}
