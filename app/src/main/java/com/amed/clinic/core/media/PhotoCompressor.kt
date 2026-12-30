package com.amed.clinic.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.amed.clinic.domain.model.AppResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlin.math.max

data class CompressedPhotoResult(
    val absolutePath: String,
    val sizeBytes: Long
)

/**
 * Resizes and compresses attached bill/wholesaler photos to ~150-300 KB JPEG
 * stored in `filesDir/photos/` (never bloated SQLite BLOBs).
 */
object PhotoCompressor {
    private const val MAX_EDGE_PX = 1280
    private const val TARGET_MAX_BYTES = 300 * 1024 // 300 KB
    private const val PHOTOS_DIR = "photos"
    private const val CAMERA_DIR = "camera"

    fun createTempCameraUri(context: Context): Pair<Uri, File>? {
        return runCatching {
            val dir = File(context.cacheDir, CAMERA_DIR)
            if (!dir.exists()) dir.mkdirs()
            val tmpFile = File(dir, "capture_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                tmpFile
            )
            uri to tmpFile
        }.getOrNull()
    }

    suspend fun compressFromUri(
        context: Context,
        sourceUri: Uri,
        prefix: String = "bill"
    ): AppResult<CompressedPhotoResult> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            // 1. Bounds decode first to keep RAM low on 2-3 GB devices.
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return@withContext AppResult.Error("Unable to read image.")

            val maxDim = max(bounds.outWidth, bounds.outHeight)
            val rawBitmap = if (maxDim > 0) {
                var sampleSize = 1
                while (maxDim / sampleSize > MAX_EDGE_PX * 2) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                resolver.openInputStream(sourceUri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                }
            } else {
                null
            } ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                runCatching {
                    val src = ImageDecoder.createSource(resolver, sourceUri)
                    ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                        decoder.isMutableRequired = true
                        val maxSide = max(info.size.width, info.size.height)
                        if (maxSide > MAX_EDGE_PX) {
                            val ratio = MAX_EDGE_PX.toFloat() / maxSide.toFloat()
                            decoder.setTargetSize(
                                (info.size.width * ratio).toInt().coerceAtLeast(1),
                                (info.size.height * ratio).toInt().coerceAtLeast(1)
                            )
                        }
                    }
                }.getOrNull()
            } else {
                null
            } ?: return@withContext AppResult.Error("Could not decode image format.")

            // 2. Read EXIF rotation safely.
            val rotationDegrees = runCatching {
                resolver.openInputStream(sourceUri)?.use { stream ->
                    val exif = ExifInterface(stream)
                    when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                } ?: 0f
            }.getOrDefault(0f)

            val oriented = if (rotationDegrees != 0f) {
                val matrix = Matrix().apply { postRotate(rotationDegrees) }
                Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true).also {
                    if (it != rawBitmap) rawBitmap.recycle()
                }
            } else {
                rawBitmap
            }

            // 3. Scale down to max 1280px edge.
            val curMax = max(oriented.width, oriented.height)
            val scaled = if (curMax > MAX_EDGE_PX) {
                val ratio = MAX_EDGE_PX.toFloat() / curMax.toFloat()
                val newW = (oriented.width * ratio).toInt().coerceAtLeast(1)
                val newH = (oriented.height * ratio).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(oriented, newW, newH, true).also {
                    if (it != oriented) oriented.recycle()
                }
            } else {
                oriented
            }

            // 4. Iterative JPEG compression targeting <= 300 KB.
            var quality = 82
            val outStream = ByteArrayOutputStream()
            do {
                outStream.reset()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, outStream)
                quality -= 10
            } while (outStream.size() > TARGET_MAX_BYTES && quality >= 40)

            scaled.recycle()

            val photosDir = File(context.filesDir, PHOTOS_DIR)
            if (!photosDir.exists()) photosDir.mkdirs()
            val outFile = File(photosDir, "${prefix}_${System.currentTimeMillis()}.jpg")
            outFile.writeBytes(outStream.toByteArray())

            AppResult.Success(
                CompressedPhotoResult(
                    absolutePath = outFile.absolutePath,
                    sizeBytes = outFile.length()
                )
            )
        } catch (e: IOException) {
            AppResult.Error("Storage full. Free up space and try again.", e)
        } catch (e: OutOfMemoryError) {
            AppResult.Error("Image too large. Select a smaller photo.", e)
        } catch (e: Exception) {
            val detail = e.localizedMessage?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
            AppResult.Error("Unable to save photo$detail.", e)
        }
    }

    fun loadThumbnailBitmap(path: String?, maxEdge: Int = 320): Bitmap? {
        if (path.isNullOrBlank()) return null
        return runCatching {
            val file = File(path)
            if (!file.exists()) return@runCatching null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            val maxDim = max(bounds.outWidth, bounds.outHeight)
            var sample = 1
            while (maxDim / sample > maxEdge * 2) sample *= 2
            BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
        }.getOrNull()
    }

    fun deletePhotoQuietly(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val f = File(path)
            if (f.exists()) f.delete()
        }
    }
}
