package com.example.storage

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class GalleryMediaItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val dateAddedSec: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long = 0L,
    val isVideo: Boolean = false,
    val relativePath: String = "DCIM/PixelProAI/"
)

data class MediaExifInfo(
    val fileName: String,
    val resolution: String,
    val fileSizeFormatted: String,
    val dateTaken: String,
    val cameraModel: String,
    val iso: String,
    val shutterSpeed: String,
    val aperture: String,
    val focalLength: String,
    val orientation: String,
    val locationPath: String,
    val durationFormatted: String? = null
)

class MediaStorageManager(private val context: Context) {

    private val resolver: ContentResolver = context.contentResolver

    fun hasSufficientStorage(minBytes: Long = 20L * 1024L * 1024L): Boolean {
        return runCatching {
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM)
            val stat = StatFs(dir.path)
            stat.availableBytes >= minBytes
        }.getOrDefault(true)
    }

    suspend fun saveBitmapToGallery(
        bitmap: Bitmap,
        prefix: String = "IMG",
        processingTag: String = "HybridAuto",
        quality: Int = 96,
        exifSourceBytes: ByteArray? = null
    ): Result<Uri> = withContext(Dispatchers.IO) {
        if (!hasSufficientStorage()) {
            return@withContext Result.failure(
                IllegalStateException("Insufficient storage space to save photo.")
            )
        }
        runCatching {
            val timestamp = fileTimestamp()
            val fileName = "${prefix}_${timestamp}_${processingTag}.jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.DATE_ADDED, System.currentTimeMillis() / 1000L)
                put(MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis())
                put(MediaStore.Images.Media.WIDTH, bitmap.width)
                put(MediaStore.Images.Media.HEIGHT, bitmap.height)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, RELATIVE_PATH)
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Failed to create MediaStore entry for $fileName")

            try {
                resolver.openOutputStream(uri)?.use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)) {
                        error("JPEG compression failed for $fileName")
                    }
                    out.flush()
                } ?: error("Could not open OutputStream for $uri")

                // Copy EXIF camera metadata when available
                if (exifSourceBytes != null) {
                    runCatching { copyBasicExif(exifSourceBytes, uri, bitmap.width, bitmap.height) }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val doneValues = ContentValues().apply {
                        put(MediaStore.Images.Media.IS_PENDING, 0)
                    }
                    resolver.update(uri, doneValues, null, null)
                }
                uri
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        }
    }

    suspend fun saveJpegBytesToGallery(
        bytes: ByteArray,
        prefix: String = "IMG"
    ): Result<Uri> = withContext(Dispatchers.IO) {
        if (!hasSufficientStorage()) {
            return@withContext Result.failure(
                IllegalStateException("Insufficient storage space to save photo.")
            )
        }
        runCatching {
            val fileName = "${prefix}_${fileTimestamp()}.jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.DATE_ADDED, System.currentTimeMillis() / 1000L)
                put(MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, RELATIVE_PATH)
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Failed to create MediaStore entry for $fileName")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: error("Could not open OutputStream for $uri")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                    resolver.update(uri, done, null, null)
                }
                uri
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        }
    }

    fun buildVideoContentValues(prefix: String = "VID"): ContentValues {
        val fileName = "${prefix}_${fileTimestamp()}.mp4"
        return ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.DATE_ADDED, System.currentTimeMillis() / 1000L)
            put(MediaStore.Video.Media.DATE_TAKEN, System.currentTimeMillis())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, RELATIVE_PATH)
            }
        }
    }

    suspend fun loadGalleryMedia(): List<GalleryMediaItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<GalleryMediaItem>()
        items.addAll(queryImages())
        items.addAll(queryVideos())
        items.sortedByDescending { it.dateAddedSec }
    }

    private fun queryImages(): List<GalleryMediaItem> {
        val list = mutableListOf<GalleryMediaItem>()
        val projection = buildList {
            add(MediaStore.Images.Media._ID)
            add(MediaStore.Images.Media.DISPLAY_NAME)
            add(MediaStore.Images.Media.MIME_TYPE)
            add(MediaStore.Images.Media.DATE_ADDED)
            add(MediaStore.Images.Media.SIZE)
            add(MediaStore.Images.Media.WIDTH)
            add(MediaStore.Images.Media.HEIGHT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Images.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
        } else {
            null
        }
        val selectionArgs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            arrayOf("%PixelProAI%")
        } else {
            null
        }

        runCatching {
            resolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                val wCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
                val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
                } else -1

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                    list.add(
                        GalleryMediaItem(
                            id = id,
                            uri = uri,
                            displayName = cursor.getString(nameCol) ?: "Photo.jpg",
                            mimeType = cursor.getString(mimeCol) ?: "image/jpeg",
                            dateAddedSec = cursor.getLong(dateCol),
                            sizeBytes = cursor.getLong(sizeCol),
                            width = cursor.getInt(wCol),
                            height = cursor.getInt(hCol),
                            isVideo = false,
                            relativePath = if (pathCol >= 0) cursor.getString(pathCol) ?: RELATIVE_PATH else RELATIVE_PATH
                        )
                    )
                }
            }
        }.onFailure { Log.e(TAG, "Error querying images", it) }

        return list
    }

    private fun queryVideos(): List<GalleryMediaItem> {
        val list = mutableListOf<GalleryMediaItem>()
        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.MIME_TYPE)
            add(MediaStore.Video.Media.DATE_ADDED)
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.WIDTH)
            add(MediaStore.Video.Media.HEIGHT)
            add(MediaStore.Video.Media.DURATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ?"
        } else {
            null
        }
        val selectionArgs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            arrayOf("%PixelProAI%")
        } else {
            null
        }

        runCatching {
            resolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val wCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                } else -1

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                    list.add(
                        GalleryMediaItem(
                            id = id,
                            uri = uri,
                            displayName = cursor.getString(nameCol) ?: "Video.mp4",
                            mimeType = cursor.getString(mimeCol) ?: "video/mp4",
                            dateAddedSec = cursor.getLong(dateCol),
                            sizeBytes = cursor.getLong(sizeCol),
                            width = cursor.getInt(wCol),
                            height = cursor.getInt(hCol),
                            durationMs = cursor.getLong(durCol),
                            isVideo = true,
                            relativePath = if (pathCol >= 0) cursor.getString(pathCol) ?: RELATIVE_PATH else RELATIVE_PATH
                        )
                    )
                }
            }
        }.onFailure { Log.e(TAG, "Error querying videos", it) }

        return list
    }

    suspend fun deleteMedia(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            resolver.delete(uri, null, null) > 0
        }.onFailure {
            Log.e(TAG, "Failed to delete $uri", it)
        }.getOrDefault(false)
    }

    fun buildShareIntent(uri: Uri, mimeType: String): Intent {
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    suspend fun decodeBitmapSafely(uri: Uri, maxDimension: Int = 1600): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sampleSize = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > maxDimension * 1.4f) {
                    sampleSize *= 2
                }
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val decoded = resolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                } ?: return@runCatching null

                val rotation = resolver.openInputStream(uri)?.use {
                    readExifRotationDegrees(ExifInterface(it))
                } ?: 0

                val rotated = if (rotation != 0) {
                    val m = Matrix().apply { postRotate(rotation.toFloat()) }
                    val r = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true)
                    if (r != decoded) decoded.recycle()
                    r
                } else decoded

                if (maxOf(rotated.width, rotated.height) > maxDimension) {
                    val scale = maxDimension.toFloat() / maxOf(rotated.width, rotated.height)
                    val scaled = Bitmap.createScaledBitmap(
                        rotated,
                        (rotated.width * scale).toInt().coerceAtLeast(1),
                        (rotated.height * scale).toInt().coerceAtLeast(1),
                        true
                    )
                    if (scaled != rotated) rotated.recycle()
                    scaled
                } else {
                    rotated
                }
            }.onFailure { Log.e(TAG, "Error decoding bitmap from $uri", it) }.getOrNull()
        }

    suspend fun readExifInfo(item: GalleryMediaItem): MediaExifInfo = withContext(Dispatchers.IO) {
        val dateFormat = SimpleDateFormat("MMM dd, yyyy · HH:mm:ss", Locale.getDefault())
        val fallbackDate = dateFormat.format(Date(item.dateAddedSec * 1000L))
        val sizeText = formatBytes(item.sizeBytes)
        val resText = if (item.width > 0 && item.height > 0) "${item.width} × ${item.height}" else "Unknown"

        if (item.isVideo) {
            return@withContext MediaExifInfo(
                fileName = item.displayName,
                resolution = resText,
                fileSizeFormatted = sizeText,
                dateTaken = fallbackDate,
                cameraModel = "${Build.MANUFACTURER} ${Build.MODEL}",
                iso = "Auto",
                shutterSpeed = "Auto",
                aperture = "Video",
                focalLength = "—",
                orientation = "Normal",
                locationPath = item.relativePath,
                durationFormatted = formatDuration(item.durationMs)
            )
        }

        val exif = runCatching {
            resolver.openInputStream(item.uri)?.use { ExifInterface(it) }
        }.getOrNull()

        val model = listOfNotNull(
            exif?.getAttribute(ExifInterface.TAG_MAKE),
            exif?.getAttribute(ExifInterface.TAG_MODEL)
        ).joinToString(" ").ifBlank { "${Build.MANUFACTURER} ${Build.MODEL}" }

        val iso = exif?.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
            ?.let { "ISO $it" } ?: "Auto"
        val exposure = exif?.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, 0.0)
            ?.takeIf { it > 0.0 }
            ?.let {
                if (it >= 0.4) String.format(Locale.US, "%.1fs", it)
                else "1/${(1.0 / it).toInt().coerceAtLeast(1)}s"
            } ?: "Auto"
        val aperture = exif?.getAttributeDouble(ExifInterface.TAG_F_NUMBER, 0.0)
            ?.takeIf { it > 0.0 }
            ?.let { String.format(Locale.US, "f/%.1f", it) } ?: "—"
        val focal = exif?.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, 0.0)
            ?.takeIf { it > 0.0 }
            ?.let { String.format(Locale.US, "%.1f mm", it) } ?: "—"
        val dateTaken = exif?.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) ?: fallbackDate
        val orientation = "${exif?.let { readExifRotationDegrees(it) } ?: 0}°"

        MediaExifInfo(
            fileName = item.displayName,
            resolution = resText,
            fileSizeFormatted = sizeText,
            dateTaken = dateTaken,
            cameraModel = model,
            iso = iso,
            shutterSpeed = exposure,
            aperture = aperture,
            focalLength = focal,
            orientation = orientation,
            locationPath = item.relativePath
        )
    }

    private fun copyBasicExif(sourceBytes: ByteArray, destUri: Uri, width: Int, height: Int) {
        val src = ExifInterface(ByteArrayInputStream(sourceBytes))
        resolver.openFileDescriptor(destUri, "rw")?.use { pfd ->
            val dst = ExifInterface(pfd.fileDescriptor)
            val tags = listOf(
                ExifInterface.TAG_MAKE,
                ExifInterface.TAG_MODEL,
                ExifInterface.TAG_DATETIME_ORIGINAL,
                ExifInterface.TAG_EXPOSURE_TIME,
                ExifInterface.TAG_F_NUMBER,
                ExifInterface.TAG_FOCAL_LENGTH,
                ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
                ExifInterface.TAG_WHITE_BALANCE,
                ExifInterface.TAG_FLASH
            )
            tags.forEach { tag ->
                src.getAttribute(tag)?.let { dst.setAttribute(tag, it) }
            }
            dst.setAttribute(ExifInterface.TAG_IMAGE_WIDTH, width.toString())
            dst.setAttribute(ExifInterface.TAG_IMAGE_LENGTH, height.toString())
            dst.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
            dst.setAttribute(ExifInterface.TAG_SOFTWARE, "Pixel Pro AI Camera")
            dst.saveAttributes()
        }
    }

    companion object {
        const val RELATIVE_PATH = "DCIM/PixelProAI/"
        private const val TAG = "MediaStorageManager"

        fun readExifRotationDegrees(exif: ExifInterface): Int {
            return when (
                exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            ) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        }

        fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "—"
            val kb = bytes / 1024.0
            val mb = kb / 1024.0
            return if (mb >= 1.0) String.format(Locale.US, "%.2f MB", mb)
            else String.format(Locale.US, "%.0f KB", kb)
        }

        fun formatDuration(ms: Long): String {
            val totalSec = (ms / 1000L).coerceAtLeast(0L)
            val min = totalSec / 60L
            val sec = totalSec % 60L
            return String.format(Locale.US, "%02d:%02d", min, sec)
        }

        private fun fileTimestamp(): String =
            SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
    }
}
