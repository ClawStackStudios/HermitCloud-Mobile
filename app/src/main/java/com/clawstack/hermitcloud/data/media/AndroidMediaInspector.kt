package com.clawstack.hermitcloud.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import com.clawstack.hermitcloud.crypto.PrivateAssetMeta
import com.clawstack.hermitcloud.crypto.ThumbHashCodec
import java.io.ByteArrayOutputStream
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

data class InspectedLocalMedia(
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val mediaKind: String, // "image" | "video"
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val capturedAtMs: Long,
    val capturedYear: Int,
    val capturedMonth: Int,
    val capturedDay: Int,
    val cameraLabel: String,
    val thumbWebpBytes: ByteArray,
    val privateMeta: PrivateAssetMeta
)

object AndroidMediaInspector {
    private const val MAX_THUMB_EDGE = 360
    private val EXIF_WALL_RE = Regex("^(\\d{4}):(\\d{2}):(\\d{2})[ T](\\d{2}):(\\d{2}):(\\d{2})")

    fun openOriginalStream(context: Context, uri: Uri): java.io.InputStream? {
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            uri.authority == MediaStore.AUTHORITY &&
            !uri.toString().contains("/picker/")
        ) {
            val origUri = runCatching { MediaStore.setRequireOriginal(uri) }.getOrNull()
            if (origUri != null) {
                runCatching { resolver.openInputStream(origUri) }.getOrNull()?.let { return it }
            }
        }
        return resolver.openInputStream(uri)
    }

    fun inspectUri(context: Context, uri: Uri, fallbackModifiedMs: Long = System.currentTimeMillis()): InspectedLocalMedia {
        val resolver = context.contentResolver
        val rawMime = resolver.getType(uri) ?: "image/jpeg"
        val isVideo = rawMime.startsWith("video/", ignoreCase = true)

        var displayName = "capture_${System.currentTimeMillis()}.${if (isVideo) "mp4" else "jpg"}"
        var sizeBytes = 0L
        var storeDateMs = fallbackModifiedMs
        resolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0 && !cursor.isNull(nameIdx)) displayName = cursor.getString(nameIdx)
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
            }
        }
        if (sizeBytes <= 0L) {
            sizeBytes = resolver.openAssetFileDescriptor(uri, "r")?.use { it.length.coerceAtLeast(0L) } ?: 0L
        }

        return if (isVideo) {
            inspectVideo(context, uri, displayName, rawMime, sizeBytes, storeDateMs)
        } else {
            inspectImage(context, uri, displayName, rawMime, sizeBytes, storeDateMs)
        }
    }

    private fun inspectImage(
        context: Context,
        uri: Uri,
        fileName: String,
        mimeType: String,
        sizeBytes: Long,
        fallbackMs: Long
    ): InspectedLocalMedia {
        var exifMake: String? = null
        var exifModel: String? = null
        var exifLens: String? = null
        var exifFNum: Double? = null
        var exifExp: String? = null
        var exifIso: Int? = null
        var exifLat: Double? = null
        var exifLon: Double? = null
        var exifWall: String? = null
        var orientation = ExifInterface.ORIENTATION_NORMAL

        openOriginalStream(context, uri)?.use { stream ->
            runCatching {
                val exif = ExifInterface(stream)
                exifMake = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim()?.takeIf { it.isNotEmpty() }
                exifModel = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim()?.takeIf { it.isNotEmpty() }
                exifLens = exif.getAttribute(ExifInterface.TAG_LENS_MODEL)?.trim()?.takeIf { it.isNotEmpty() }
                exifFNum = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, -1.0).takeIf { it > 0.0 }
                exifExp = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)?.trim()?.takeIf { it.isNotEmpty() }
                exifIso = exif.getAttributeInt(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, -1).takeIf { it > 0 }
                exifWall = (exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME))?.trim()
                orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)

                val latLong = exif.latLong
                if (latLong != null && !(abs(latLong[0]) < 1e-6 && abs(latLong[1]) < 1e-6)) {
                    exifLat = latLong[0]
                    exifLon = latLong[1]
                }
            }
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openOriginalStream(context, uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val rawW = bounds.outWidth.coerceAtLeast(1)
        val rawH = bounds.outHeight.coerceAtLeast(1)

        var sample = 1
        while (max(rawW / sample, rawH / sample) > MAX_THUMB_EDGE * 2) {
            sample *= 2
        }

        val decoded = openOriginalStream(context, uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)

        val oriented = applyExifOrientation(decoded, orientation)
        val swapped = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
            orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
            orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
            orientation == ExifInterface.ORIENTATION_TRANSVERSE
        val finalW = if (swapped) rawH else rawW
        val finalH = if (swapped) rawW else rawH

        val thumbBitmap = scaleDown(oriented, MAX_THUMB_EDGE)
        val thumbHash = ThumbHashCodec.encodeFromBitmap(thumbBitmap)
        val webpBytes = compressWebp(thumbBitmap)
        if (thumbBitmap !== oriented) thumbBitmap.recycle()
        oriented.recycle()

        val capture = parseWallClockOrFallback(exifWall, fallbackMs)
        val cameraLabel = buildCameraLabel(exifMake, exifModel)

        return InspectedLocalMedia(
            fileName = fileName,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            mediaKind = "image",
            width = finalW,
            height = finalH,
            durationMs = 0L,
            capturedAtMs = capture.epochMs.coerceAtLeast(0L),
            capturedYear = capture.year,
            capturedMonth = capture.month,
            capturedDay = capture.day,
            cameraLabel = cameraLabel,
            thumbWebpBytes = webpBytes,
            privateMeta = PrivateAssetMeta(
                thumbHash = thumbHash,
                latitude = exifLat,
                longitude = exifLon,
                make = exifMake,
                model = exifModel,
                lens = exifLens,
                fNumber = exifFNum,
                exposureTime = exifExp,
                iso = exifIso,
                originalCapturedIso = capture.isoWall
            )
        )
    }

    private fun inspectVideo(
        context: Context,
        uri: Uri,
        fileName: String,
        mimeType: String,
        sizeBytes: Long,
        fallbackMs: Long
    ): InspectedLocalMedia {
        val retriever = MediaMetadataRetriever()
        var width = 1280
        var height = 720
        var durationMs = 0L
        var rotation = 0
        var videoDateRaw: String? = null
        var frame: Bitmap? = null

        try {
            retriever.setDataSource(context, uri)
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 1280
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 720
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            videoDateRaw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)
            frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    250_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    MAX_THUMB_EDGE,
                    MAX_THUMB_EDGE
                ) ?: retriever.getScaledFrameAtTime(
                    0L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    MAX_THUMB_EDGE,
                    MAX_THUMB_EDGE
                )
            } else {
                retriever.getFrameAtTime(250_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(0L)
            }
        } catch (_: Throwable) {
        } finally {
            runCatching { retriever.release() }
        }

        val swapped = rotation == 90 || rotation == 270
        val finalW = if (swapped) height else width
        val finalH = if (swapped) width else height

        val safeFrame = frame ?: Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val thumbBitmap = scaleDown(safeFrame, MAX_THUMB_EDGE)
        val thumbHash = ThumbHashCodec.encodeFromBitmap(thumbBitmap)
        val webpBytes = compressWebp(thumbBitmap)
        if (thumbBitmap !== safeFrame) thumbBitmap.recycle()
        safeFrame.recycle()

        val parsedVideoMs = parseVideoMetadataDate(videoDateRaw) ?: fallbackMs
        val capture = parseWallClockOrFallback(null, parsedVideoMs)

        return InspectedLocalMedia(
            fileName = fileName,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            mediaKind = "video",
            width = finalW.coerceAtLeast(1),
            height = finalH.coerceAtLeast(1),
            durationMs = durationMs.coerceAtLeast(0L),
            capturedAtMs = capture.epochMs.coerceAtLeast(0L),
            capturedYear = capture.year,
            capturedMonth = capture.month,
            capturedDay = capture.day,
            cameraLabel = "",
            thumbWebpBytes = webpBytes,
            privateMeta = PrivateAssetMeta(
                thumbHash = thumbHash,
                originalCapturedIso = capture.isoWall
            )
        )
    }

    private fun parseVideoMetadataDate(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val clean = raw.trim()
        val formats = listOf("yyyyMMdd'T'HHmmss.SSS'Z'", "yyyyMMdd'T'HHmmss'Z'", "yyyy-MM-dd HH:mm:ss")
        for (pattern in formats) {
            val parsed = runCatching {
                java.text.SimpleDateFormat(pattern, java.util.Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(clean)?.time
            }.getOrNull()
            if (parsed != null && parsed > 0L) return parsed
        }
        return null
    }

    private data class CaptureParts(val epochMs: Long, val year: Int, val month: Int, val day: Int, val isoWall: String)

    private fun parseWallClockOrFallback(exifWall: String?, fallbackMs: Long): CaptureParts {
        if (!exifWall.isNullOrBlank()) {
            val match = EXIF_WALL_RE.find(exifWall)
            if (match != null) {
                val y = match.groupValues[1].toIntOrNull() ?: 1970
                val m = match.groupValues[2].toIntOrNull()?.coerceIn(1, 12) ?: 1
                val d = match.groupValues[3].toIntOrNull()?.coerceIn(1, 31) ?: 1
                val hh = match.groupValues[4].toIntOrNull()?.coerceIn(0, 23) ?: 0
                val mm = match.groupValues[5].toIntOrNull()?.coerceIn(0, 59) ?: 0
                val ss = match.groupValues[6].toIntOrNull()?.coerceIn(0, 59) ?: 0
                if (y in 1970..3000) {
                    val cal = Calendar.getInstance(TimeZone.getDefault()).apply {
                        set(y, m - 1, d, hh, mm, ss)
                        set(Calendar.MILLISECOND, 0)
                    }
                    val iso = "%04d-%02d-%02dT%02d:%02d:%02d".format(y, m, d, hh, mm, ss)
                    return CaptureParts(cal.timeInMillis, y, m, d, iso)
                }
            }
        }
        val safeMs = fallbackMs.coerceAtLeast(0L)
        val cal = Calendar.getInstance(TimeZone.getDefault()).apply { timeInMillis = safeMs }
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        val hh = cal.get(Calendar.HOUR_OF_DAY)
        val mm = cal.get(Calendar.MINUTE)
        val ss = cal.get(Calendar.SECOND)
        return CaptureParts(
            epochMs = safeMs,
            year = y,
            month = m,
            day = d,
            isoWall = "%04d-%02d-%02dT%02d:%02d:%02d".format(y, m, d, hh, mm, ss)
        )
    }

    private fun buildCameraLabel(make: String?, model: String?): String {
        val mk = make?.trim().orEmpty()
        val md = model?.trim().orEmpty()
        val combined = when {
            mk.isEmpty() -> md
            md.isEmpty() -> mk
            md.startsWith(mk, ignoreCase = true) -> md
            else -> "$mk $md"
        }
        return combined.take(160)
    }

    private fun applyExifOrientation(src: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return src
        }
        val rotated = Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
        if (rotated !== src) src.recycle()
        return rotated
    }

    private fun scaleDown(src: Bitmap, maxEdge: Int): Bitmap {
        val longest = max(src.width, src.height)
        if (longest <= maxEdge) return src
        val ratio = maxEdge.toFloat() / longest.toFloat()
        val targetW = (src.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (src.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, targetW, targetH, true)
    }

    private fun compressWebp(bitmap: Bitmap): ByteArray {
        val out = ByteArrayOutputStream()
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        bitmap.compress(format, 80, out)
        return out.toByteArray()
    }
}
