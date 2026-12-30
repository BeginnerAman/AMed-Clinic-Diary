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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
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

sealed interface UpdateCheckResult {
    data class Available(val info: RemoteVersionInfo) : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data object Offline : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
    data object SkippedRateLimit : UpdateCheckResult
}

class GitHubUpdater(
    context: Context,
    private val prefs: AppPrefs
) {
    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _availableUpdate = MutableStateFlow<RemoteVersionInfo?>(null)
    val availableUpdate: StateFlow<RemoteVersionInfo?> = _availableUpdate.asStateFlow()

    private fun isOnline(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /**
     * Loads any previously cached update from DataStore.
     * Auto-clears stale cache once the app has been updated to that version or newer.
     */
    suspend fun loadCachedUpdate(): RemoteVersionInfo? = withContext(Dispatchers.IO) {
        val raw = prefs.getCachedUpdateJson() ?: run {
            cleanupOldCachedApks(keepVersionName = null)
            return@withContext null
        }
        val info = runCatching { json.decodeFromString<RemoteVersionInfo>(raw) }.getOrNull()
        if (info != null && info.versionCode > BuildConfig.VERSION_CODE) {
            _availableUpdate.value = info
            cleanupOldCachedApks(keepVersionName = info.versionName)
            info
        } else {
            prefs.saveCachedUpdateJson(null)
            _availableUpdate.value = null
            cleanupOldCachedApks(keepVersionName = null)
            null
        }
    }

    suspend fun shouldShowLaunchPopup(todayEpochDay: Long = DateFormatters.todayEpochDay()): Boolean {
        val update = _availableUpdate.value ?: return false
        if (update.versionCode <= BuildConfig.VERSION_CODE) return false
        val dismissedVersion = prefs.getDismissedUpdateVersionCode()
        val dismissedDay = prefs.getUpdateDismissedEpochDay()
        // Only suppress the specific version the user dismissed today; a newer version always pops up.
        return !(dismissedVersion == update.versionCode && dismissedDay == todayEpochDay)
    }

    suspend fun dismissPopupForToday(todayEpochDay: Long = DateFormatters.todayEpochDay()) {
        val currentVersion = _availableUpdate.value?.versionCode ?: return
        prefs.setDismissedUpdateVersionCode(currentVersion)
        prefs.setUpdateDismissedEpochDay(todayEpochDay)
    }

    /**
     * Checks GitHub `version.json` with cache-busting headers and a 5-minute launch cooldown
     * (manual checks always hit the network fresh and also query GitHub Contents API if raw CDN is stale).
     * Keeps `_availableUpdate` cached across app restarts until the new APK is installed.
     */
    suspend fun checkForUpdate(forceManual: Boolean = false): UpdateCheckResult = withContext(Dispatchers.IO) {
        loadCachedUpdate()

        val urlStr = BuildConfig.UPDATE_VERSION_JSON_URL.trim()
        if (urlStr.isEmpty()) {
            return@withContext UpdateCheckResult.Error("Update feed not configured.")
        }
        if (!isOnline()) {
            val cached = _availableUpdate.value
            return@withContext if (cached != null) UpdateCheckResult.Available(cached) else UpdateCheckResult.Offline
        }

        val nowMs = System.currentTimeMillis()
        val today = DateFormatters.todayEpochDay()
        val cooldownMs = 5L * 60L * 1000L
        if (!forceManual && (nowMs - prefs.getLastUpdateCheckMs()) < cooldownMs) {
            val cached = _availableUpdate.value
            return@withContext if (cached != null) UpdateCheckResult.Available(cached) else UpdateCheckResult.SkippedRateLimit
        }

        // Primary: cache-busted configured URL (zero GitHub API rate-limit pressure).
        var latestInfo = fetchRemoteVersionInfo(appendCacheBuster(urlStr, nowMs), acceptHeader = "application/json")
        val rawFailed = latestInfo == null

        // Fallback: GitHub Contents API (60s CDN vs 300s raw Fastly CDN) when manual checking
        // or when raw returned an error or appeared up-to-date right after a new release push.
        val apiUrl = toGitHubContentsApiUrl(urlStr)
        if (apiUrl != null && (forceManual || rawFailed) &&
            (latestInfo == null || latestInfo.versionCode <= BuildConfig.VERSION_CODE)
        ) {
            val apiInfo = fetchRemoteVersionInfo(apiUrl, acceptHeader = "application/vnd.github.raw+json")
            if (apiInfo != null && (latestInfo == null || apiInfo.versionCode >= latestInfo.versionCode)) {
                latestInfo = apiInfo
            }
        }

        if (latestInfo == null) {
            val cached = _availableUpdate.value
            return@withContext if (cached != null && !forceManual) {
                UpdateCheckResult.Available(cached)
            } else {
                UpdateCheckResult.Error("Could not check updates right now.")
            }
        }

        prefs.setLastUpdateCheckEpochDay(today)
        prefs.setLastUpdateCheckMs(nowMs)
        if (latestInfo.versionCode > BuildConfig.VERSION_CODE) {
            prefs.saveCachedUpdateJson(json.encodeToString(latestInfo))
            _availableUpdate.value = latestInfo
            UpdateCheckResult.Available(latestInfo)
        } else {
            prefs.saveCachedUpdateJson(null)
            _availableUpdate.value = null
            UpdateCheckResult.UpToDate
        }
    }

    private fun fetchRemoteVersionInfo(urlStr: String, acceptHeader: String): RemoteVersionInfo? {
        return try {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                requestMethod = "GET"
                useCaches = false
                setRequestProperty("Accept", acceptHeader)
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("Pragma", "no-cache")
                setRequestProperty("User-Agent", "AMed-Clinic-Updater/${BuildConfig.VERSION_NAME}")
            }
            conn.useDisconnect {
                if (it.responseCode != HttpURLConnection.HTTP_OK) return@useDisconnect null
                val body = it.inputStream.bufferedReader(Charsets.UTF_8).use { r -> r.readText() }
                json.decodeFromString<RemoteVersionInfo>(body)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun appendCacheBuster(urlStr: String, nowMs: Long): String {
        val separator = if ('?' in urlStr) '&' else '?'
        return "$urlStr${separator}t=$nowMs"
    }

    /**
     * Converts `https://raw.githubusercontent.com/<owner>/<repo>/<branch>/<path>`
     * to `https://api.github.com/repos/<owner>/<repo>/contents/<path>?ref=<branch>`
     * which refreshes in ~60s instead of Fastly's 300s raw CDN cache.
     */
    private fun toGitHubContentsApiUrl(rawUrl: String): String? {
        val regex = Regex("^https://raw\\.githubusercontent\\.com/([^/]+)/([^/]+)/([^/]+)/(.+?)(?:\\?.*)?$")
        val m = regex.matchEntire(rawUrl.trim()) ?: return null
        val (owner, repo, branch, path) = m.destructured
        return "https://api.github.com/repos/$owner/$repo/contents/$path?ref=$branch"
    }

    /**
     * Returns the already-downloaded APK file if it exists and matches the expected SHA-256
     * (so cancelling the Android installer never forces a re-download).
     */
    suspend fun getCachedApkIfValid(info: RemoteVersionInfo): File? = withContext(Dispatchers.IO) {
        val outFile = File(File(appContext.cacheDir, "updates"), "AMed-${info.versionName}.apk")
        if (!outFile.exists() || outFile.length() <= 0L) return@withContext null
        if (info.sha256.isBlank()) return@withContext outFile
        if (computeSha256(outFile).equals(info.sha256.trim(), ignoreCase = true)) {
            outFile
        } else {
            runCatching { outFile.delete() }
            null
        }
    }

    suspend fun downloadAndVerifyApk(
        info: RemoteVersionInfo,
        onProgress: (bytesRead: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): AppResult<File> = withContext(Dispatchers.IO) {
        runCatching {
            // Reuse valid already-downloaded APK without hitting the network again.
            getCachedApkIfValid(info)?.let { cached ->
                val len = cached.length()
                onProgress(len, len)
                return@runCatching cached
            }

            val updatesDir = File(appContext.cacheDir, "updates").apply { mkdirs() }
            val outFile = File(updatesDir, "AMed-${info.versionName}.apk")
            val partFile = File(updatesDir, "AMed-${info.versionName}.apk.part")
            if (partFile.exists()) runCatching { partFile.delete() }

            val conn = (URL(info.apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
            }
            conn.useDisconnect {
                if (it.responseCode !in 200..299) {
                    throw IllegalStateException("Download failed (HTTP ${it.responseCode}).")
                }
                val totalBytes = it.contentLengthLong
                var downloaded = 0L
                var lastReportBytes = 0L
                it.inputStream.use { input ->
                    partFile.outputStream().use { output ->
                        val buf = ByteArray(8192)
                        var read = input.read(buf)
                        while (read != -1) {
                            output.write(buf, 0, read)
                            downloaded += read
                            if (downloaded - lastReportBytes >= 65_536L || (totalBytes > 0L && downloaded >= totalBytes)) {
                                lastReportBytes = downloaded
                                onProgress(downloaded, totalBytes)
                            }
                            read = input.read(buf)
                        }
                    }
                }
                onProgress(downloaded, totalBytes)
            }

            if (info.sha256.isNotBlank()) {
                val hex = computeSha256(partFile)
                if (!hex.equals(info.sha256.trim(), ignoreCase = true)) {
                    partFile.delete()
                    throw SecurityException("Update file was incomplete. Please try again.")
                }
            }

            if (outFile.exists()) outFile.delete()
            if (!partFile.renameTo(outFile)) {
                partFile.copyTo(outFile, overwrite = true)
                partFile.delete()
            }
            cleanupOldCachedApks(keepVersionName = info.versionName)
            outFile
        }.fold(
            onSuccess = { AppResult.Success(it) },
            onFailure = { AppResult.Error(it.message ?: "Update download failed.", it) }
        )
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            var read = input.read(buf)
            while (read != -1) {
                digest.update(buf, 0, read)
                read = input.read(buf)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun cleanupOldCachedApks(keepVersionName: String?) {
        runCatching {
            val updatesDir = File(appContext.cacheDir, "updates")
            if (!updatesDir.exists()) return@runCatching
            val keepFile = keepVersionName?.let { "AMed-$it.apk" }
            updatesDir.listFiles()?.forEach { f ->
                val isCurrentApk = keepFile != null && f.name == keepFile
                val isOutdatedInstalled = f.name == "AMed-${BuildConfig.VERSION_NAME}.apk"
                if (isOutdatedInstalled || (!isCurrentApk && f.name.endsWith(".apk"))) {
                    f.delete()
                }
            }
        }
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
