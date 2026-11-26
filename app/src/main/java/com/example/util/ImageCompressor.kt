package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Memory-safe EXIF-aware image compression helper for KYC documents,
 * customer signatures, and payment receipts stored compactly in Firestore.
 */
object ImageCompressor {

    const val DEFAULT_MAX_LONGEST_EDGE_PX = 800
    const val DEFAULT_INITIAL_QUALITY = 65
    const val DEFAULT_MAX_RAW_BYTES = 90 * 1024
    const val MAX_FIRESTORE_BASE64_CHARS = 150_000
    const val DATA_URI_PREFIX = "data:image/jpeg;base64,"

    fun isHttpUrl(value: String): Boolean {
        val trimmed = value.trim()
        return trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true)
    }

    fun stripDataUriPrefix(base64OrDataUri: String): String {
        val trimmed = base64OrDataUri.trim()
        if (trimmed.startsWith("data:", ignoreCase = true)) {
            val markerIdx = trimmed.indexOf("base64,", ignoreCase = true)
            if (markerIdx >= 0) {
                return trimmed.substring(markerIdx + "base64,".length).trim()
            }
            val commaIdx = trimmed.indexOf(',')
            if (commaIdx >= 0) {
                return trimmed.substring(commaIdx + 1).trim()
            }
        }
        return trimmed
    }

    suspend fun compressUriToBase64(
        context: Context,
        uri: Uri,
        maxLongestEdge: Int = DEFAULT_MAX_LONGEST_EDGE_PX,
        initialQuality: Int = DEFAULT_INITIAL_QUALITY,
        maxRawBytes: Int = DEFAULT_MAX_RAW_BYTES
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val orientation = resolver.openInputStream(uri)?.use { exifStream ->
                runCatching {
                    ExifInterface(exifStream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: throw IllegalArgumentException("Unable to read selected image file.")

            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                throw IllegalArgumentException("Selected file is not a valid image.")
            }

            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxLongestEdge)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: throw IllegalStateException("Failed to decode image bitmap.")

            try {
                val oriented = applyExifOrientation(decoded, orientation)
                try {
                    encodeBitmapToBoundedBase64(
                        bitmap = oriented,
                        maxLongestEdge = maxLongestEdge,
                        initialQuality = initialQuality,
                        maxRawBytes = maxRawBytes
                    )
                } finally {
                    if (oriented !== decoded) {
                        oriented.recycle()
                    }
                }
            } finally {
                if (!decoded.isRecycled) {
                    decoded.recycle()
                }
            }
        }
    }

    suspend fun compressBitmapToBase64(
        bitmap: Bitmap,
        maxLongestEdge: Int = DEFAULT_MAX_LONGEST_EDGE_PX,
        initialQuality: Int = DEFAULT_INITIAL_QUALITY,
        maxRawBytes: Int = DEFAULT_MAX_RAW_BYTES
    ): Result<String> = withContext(Dispatchers.Default) {
        runCatching {
            encodeBitmapToBoundedBase64(
                bitmap = bitmap,
                maxLongestEdge = maxLongestEdge,
                initialQuality = initialQuality,
                maxRawBytes = maxRawBytes
            )
        }
    }

    fun decodeBase64ToBitmap(base64Data: String, maxEdge: Int = DEFAULT_MAX_LONGEST_EDGE_PX): Bitmap? {
        if (base64Data.isBlank() || isHttpUrl(base64Data)) return null
        val cleanPayload = stripDataUriPrefix(base64Data)
        if (cleanPayload.isBlank()) return null
        return try {
            val raw = Base64.decode(cleanPayload, Base64.DEFAULT)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val opts = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxEdge)
            }
            BitmapFactory.decodeByteArray(raw, 0, raw.size, opts)
        } catch (_: Exception) {
            null
        }
    }

    private fun encodeBitmapToBoundedBase64(
        bitmap: Bitmap,
        maxLongestEdge: Int,
        initialQuality: Int,
        maxRawBytes: Int
    ): String {
        val currentLongest = max(bitmap.width, bitmap.height)
        val scaled = if (currentLongest > maxLongestEdge && currentLongest > 0) {
            val scale = maxLongestEdge.toFloat() / currentLongest.toFloat()
            val targetW = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        } else {
            bitmap
        }

        return try {
            var working = scaled
            val qualitySteps = listOf(initialQuality.coerceIn(30, 95), 55, 45, 35, 25).distinct()
            val baos = ByteArrayOutputStream()
            var finalBytes: ByteArray = ByteArray(0)

            for (attempt in 0..1) {
                for (q in qualitySteps) {
                    baos.reset()
                    working.compress(Bitmap.CompressFormat.JPEG, q, baos)
                    finalBytes = baos.toByteArray()
                    if (finalBytes.size <= maxRawBytes) break
                }
                if (finalBytes.size <= maxRawBytes) break
                // Last-resort dimension reduction if image had high-frequency detail
                if (attempt == 0 && max(working.width, working.height) > 640) {
                    val scale = 640f / max(working.width, working.height).toFloat()
                    val smaller = Bitmap.createScaledBitmap(
                        working,
                        (working.width * scale).roundToInt().coerceAtLeast(1),
                        (working.height * scale).roundToInt().coerceAtLeast(1),
                        true
                    )
                    if (working !== bitmap && working !== scaled) {
                        working.recycle()
                    }
                    working = smaller
                }
            }
            if (working !== bitmap && working !== scaled && !working.isRecycled) {
                working.recycle()
            }
            DATA_URI_PREFIX + Base64.encodeToString(finalBytes, Base64.NO_WRAP)
        } finally {
            if (scaled !== bitmap && !scaled.isRecycled) {
                scaled.recycle()
            }
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, targetMaxEdge: Int): Int {
        var inSampleSize = 1
        var longest = max(width, height)
        while (longest / 2 >= targetMaxEdge) {
            inSampleSize *= 2
            longest /= 2
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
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
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
