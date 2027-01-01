package com.amed.clinic.data.backup

import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import com.amed.clinic.core.format.DateFormatters
import com.amed.clinic.core.security.BackupCrypto
import com.amed.clinic.data.local.db.AMedDatabase
import com.amed.clinic.data.local.db.EarliestRecordScanner
import com.amed.clinic.data.local.prefs.AppPrefs
import com.amed.clinic.domain.licensing.TrialAntiResetCalculator
import com.amed.clinic.domain.model.AppResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class BackupManifest(
    val formatVersion: Int = 1,
    val dbSchemaVersion: Int = 1,
    val createdAtMs: Long,
    val patientsCount: Int,
    val visitsCount: Int,
    val medicinesCount: Int,
    val photosCount: Int,
    val includesPhotos: Boolean,
    val trialStartEpochDay: Long = 0L
)

data class BackupPreview(
    val manifest: BackupManifest,
    val stagedDir: File,
    val wasEncrypted: Boolean
)

class BackupManager(
    context: Context,
    private val db: AMedDatabase,
    private val prefs: AppPrefs
) {
    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun internalDir(): File = File(appContext.filesDir, "backups/internal").apply { mkdirs() }
    private fun preRestoreDir(): File = File(appContext.filesDir, "backups/pre_restore").apply { mkdirs() }
    private fun exportDir(): File = File(appContext.cacheDir, "exports").apply { mkdirs() }
    private fun stageDir(): File = File(appContext.cacheDir, "restore_stage").apply { mkdirs() }
    private fun photosDir(): File = File(appContext.filesDir, "photos")

    fun listInternalBackups(): List<File> {
        return internalDir().listFiles { f -> f.isFile && f.name.endsWith(".zip") }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
    }

    fun isExternalBackupOverdue(lastExternalMs: Long): Boolean {
        if (lastExternalMs <= 0L) return true
        return (System.currentTimeMillis() - lastExternalMs) > THREE_DAYS_MS
    }

    /**
     * Flushes SQLite WAL pages safely before reading the live DB file.
     */
    private fun checkpointWal() {
        runCatching {
            val sqlDb = db.openHelper.writableDatabase
            sqlDb.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        }
    }

    private suspend fun buildZipBytes(includePhotos: Boolean): ByteArray = withContext(Dispatchers.IO) {
        checkpointWal()
        val dbFile = appContext.getDatabasePath(AMedDatabase.DB_NAME)
        val patientsCount = runCatching { db.patientDao().countActive() }.getOrDefault(0)
        val visitsCount = runCatching { db.visitDao().countActive() }.getOrDefault(0)
        val medsCount = runCatching { db.medicineDao().countAll() }.getOrDefault(0)
        val photoFiles = if (includePhotos && photosDir().exists()) {
            photosDir().listFiles { f -> f.isFile }?.toList().orEmpty()
        } else {
            emptyList()
        }

        val currentTrialStartDay = runCatching { prefs.licensePrefs.first().trialStartEpochDay }.getOrDefault(0L)
        val manifest = BackupManifest(
            createdAtMs = System.currentTimeMillis(),
            patientsCount = patientsCount,
            visitsCount = visitsCount,
            medicinesCount = medsCount,
            photosCount = photoFiles.size,
            includesPhotos = includePhotos,
            trialStartEpochDay = currentTrialStartDay
        )

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(json.encodeToString(manifest).toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            if (dbFile.exists()) {
                zip.putNextEntry(ZipEntry(AMedDatabase.DB_NAME))
                FileInputStream(dbFile).use { it.copyTo(zip) }
                zip.closeEntry()
            }

            for (photo in photoFiles) {
                zip.putNextEntry(ZipEntry("photos/${photo.name}"))
                FileInputStream(photo).use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        baos.toByteArray()
    }

    /**
     * Layer 1: Rolling 7-day automatic internal backup.
     * Invoked by both WorkManager AND foreground open check (>20h throttle).
     */
    suspend fun runInternalBackupIfDue(force: Boolean = false): AppResult<File?> = withContext(Dispatchers.IO) {
        runCatching {
            val last = prefs.lastInternalBackupMs.first()
            val now = System.currentTimeMillis()
            if (!force && last > 0L && (now - last) < TWENTY_HOURS_MS) {
                return@runCatching null
            }

            val bytes = buildZipBytes(includePhotos = false)
            val stamp = SimpleDateFormat("yyyyMMdd", Locale.ENGLISH).format(Date(now))
            val outFile = File(internalDir(), "amed_auto_$stamp.zip")
            outFile.writeBytes(bytes)
            prefs.setLastInternalBackupMs(now)

            // Prune strictly beyond latest 7 internal rolling backups.
            val all = listInternalBackups()
            if (all.size > 7) {
                all.drop(7).forEach { runCatching { it.delete() } }
            }
            outFile
        }.fold(
            onSuccess = { AppResult.Success(it) },
            onFailure = { AppResult.Error("Internal backup failed.", it) }
        )
    }

    /**
     * Layer 2: Persists user-chosen Scoped Storage folder URI (survives uninstall).
     */
    suspend fun saveSafFolderUri(uri: Uri): AppResult<Unit> {
        return runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            appContext.contentResolver.takePersistableUriPermission(uri, flags)
            prefs.saveSafBackupTreeUri(uri.toString())
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Error("Unable to save folder permission.", it) }
        )
    }

    fun hasValidSafPermission(treeUriString: String?): Boolean {
        if (treeUriString.isNullOrBlank()) return false
        val target = Uri.parse(treeUriString)
        return appContext.contentResolver.persistedUriPermissions.any {
            it.uri == target && it.isWritePermission
        }
    }

    suspend fun writeExternalSafBackup(includePhotos: Boolean): AppResult<String> = withContext(Dispatchers.IO) {
        val treeUriStr = prefs.safBackupTreeUri.first()
            ?: return@withContext AppResult.Error("Select a backup folder first.")
        if (!hasValidSafPermission(treeUriStr)) {
            return@withContext AppResult.Error("Folder permission expired. Please select the folder again.")
        }

        runCatching {
            val treeUri = Uri.parse(treeUriStr)
            val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.ENGLISH).format(Date())
            val fileName = "AMed-Backup-$stamp.zip"

            val createdUri = DocumentsContract.createDocument(
                appContext.contentResolver,
                parentDocUri,
                "application/zip",
                fileName
            ) ?: throw IllegalStateException("Unable to create file in selected folder.")

            val bytes = buildZipBytes(includePhotos = includePhotos)
            appContext.contentResolver.openOutputStream(createdUri)?.use { os ->
                os.write(bytes)
                os.flush()
            } ?: throw IllegalStateException("Unable to write backup file.")

            prefs.setLastExternalBackupMs(System.currentTimeMillis())
            fileName
        }.fold(
            onSuccess = { AppResult.Success(it) },
            onFailure = { AppResult.Error(it.message ?: "External backup failed.", it) }
        )
    }

    /**
     * Layer 3: PIN-encrypted `.amedbak` export (AES-256-GCM) shareable to WhatsApp/Drive.
     */
    suspend fun exportEncryptedBackup(pin: String, includePhotos: Boolean): AppResult<File> = withContext(Dispatchers.IO) {
        runCatching {
            val zipBytes = buildZipBytes(includePhotos = includePhotos)
            val encrypted = BackupCrypto.encrypt(zipBytes, pin).getOrThrow()
            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.ENGLISH).format(Date())
            val suffix = if (includePhotos) "full" else "data"
            val outFile = File(exportDir(), "AMed_${stamp}_$suffix.amedbak")
            outFile.writeBytes(encrypted)
            prefs.setLastExternalBackupMs(System.currentTimeMillis())
            outFile
        }.fold(
            onSuccess = { AppResult.Success(it) },
            onFailure = { AppResult.Error(it.message ?: "Encrypted backup failed.", it) }
        )
    }

    fun shareExportFile(context: Context, file: File) {
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/octet-stream"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "AMed Backup File")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share Backup"))
        }
    }

    /**
     * Safe Restore Step 1: Decrypt (if `.amedbak`), unzip to temp dir, run `PRAGMA integrity_check`,
     * and return preview metadata before touching the live DB.
     */
    suspend fun inspectBackupUri(uri: Uri, pin: String?): AppResult<BackupPreview> = withContext(Dispatchers.IO) {
        runCatching {
            val rawBytes = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Unable to read backup file.")

            val isEncrypted = BackupCrypto.isEncryptedBackup(rawBytes)
            val zipBytes = if (isEncrypted) {
                if (pin.isNullOrBlank()) {
                    throw IllegalArgumentException("NEED_PIN")
                }
                BackupCrypto.decrypt(rawBytes, pin).getOrElse {
                    throw IllegalArgumentException("Incorrect backup PIN or corrupted file.")
                }
            } else {
                rawBytes
            }

            val stage = stageDir()
            stage.deleteRecursively()
            stage.mkdirs()

            ZipInputStream(zipBytes.inputStream()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val outFile = File(stage, entry.name)
                    // Zip-slip guard
                    if (!outFile.canonicalPath.startsWith(stage.canonicalPath)) {
                        throw SecurityException("Invalid backup archive entry.")
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos -> zis.copyTo(fos) }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val stagedDb = File(stage, AMedDatabase.DB_NAME)
            if (!stagedDb.exists()) {
                throw IllegalStateException("Clinic database not found in backup.")
            }

            // Run SQLite integrity check on staged copy BEFORE touching live DB.
            val checkOk = SQLiteDatabase.openDatabase(
                stagedDb.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            ).use { testDb ->
                testDb.rawQuery("PRAGMA integrity_check", null).use { c ->
                    c.moveToFirst() && c.getString(0).equals("ok", ignoreCase = true)
                }
            }
            if (!checkOk) {
                throw IllegalStateException("Backup file is corrupted. Restore cancelled.")
            }

            val manifestFile = File(stage, "manifest.json")
            val manifest = if (manifestFile.exists()) {
                json.decodeFromString<BackupManifest>(manifestFile.readText(Charsets.UTF_8))
            } else {
                BackupManifest(
                    createdAtMs = System.currentTimeMillis(),
                    patientsCount = 0,
                    visitsCount = 0,
                    medicinesCount = 0,
                    photosCount = 0,
                    includesPhotos = false
                )
            }

            BackupPreview(manifest = manifest, stagedDir = stage, wasEncrypted = isEncrypted)
        }.fold(
            onSuccess = { AppResult.Success(it) },
            onFailure = { AppResult.Error(it.message ?: "Unable to verify backup.", it) }
        )
    }

    /**
     * Safe Restore Step 2: Saves a pre-restore safety snapshot of live DB, closes Room,
     * replaces DB atomically, restores photos if present, and ratchets `trialStartEpochDay`
     * so clear-data + restore cannot reset an expired trial. Caller should restart app cleanly.
     */
    suspend fun applyStagedRestore(
        stagedDir: File,
        manifestTrialStartDay: Long = 0L
    ): AppResult<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val stagedDb = File(stagedDir, AMedDatabase.DB_NAME)
            require(stagedDb.exists()) { "Backup database not found." }

            // Compute earliest legitimate trial start BEFORE replacing the DB.
            val today = DateFormatters.todayEpochDay()
            val currentTrialStart = runCatching { prefs.licensePrefs.first().trialStartEpochDay }.getOrDefault(0L)
            val earliestDbDay = EarliestRecordScanner.readFromFile(stagedDb)
            val effectiveTrialStart = TrialAntiResetCalculator.resolveEarliestTrialStartDay(
                currentTrialStartDay = currentTrialStart,
                manifestTrialStartDay = manifestTrialStartDay,
                earliestRecordEpochDay = earliestDbDay,
                todayEpochDay = today
            )

            // Auto pre-restore safety snapshot
            checkpointWal()
            val liveDb = appContext.getDatabasePath(AMedDatabase.DB_NAME)
            if (liveDb.exists()) {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ENGLISH).format(Date())
                liveDb.copyTo(File(preRestoreDir(), "pre_restore_$stamp.db"), overwrite = true)
            }

            // Close active Room connection cleanly and replace DB + clear old WAL/SHM.
            db.close()
            File(liveDb.absolutePath + "-wal").delete()
            File(liveDb.absolutePath + "-shm").delete()
            stagedDb.copyTo(liveDb, overwrite = true)

            val stagedPhotos = File(stagedDir, "photos")
            if (stagedPhotos.exists()) {
                val targetPhotos = photosDir().apply { mkdirs() }
                stagedPhotos.listFiles { f -> f.isFile }?.forEach { photo ->
                    photo.copyTo(File(targetPhotos, photo.name), overwrite = true)
                }
            }

            prefs.ratchetTrialStartDay(effectiveTrialStart)
            stagedDir.deleteRecursively()
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Error(it.message ?: "Restore failed.", it) }
        )
    }

    companion object {
        const val TWENTY_HOURS_MS = 20L * 60L * 60L * 1000L
        const val THREE_DAYS_MS = 3L * 24L * 60L * 60L * 1000L
    }
}
