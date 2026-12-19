package com.example.util

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Memory-safe EXIF-aware image compression helper for KYC documents,
 * customer signatures, and payment receipts stored compactly in Firestore.
 *
 * Uses two-pass stream decoding (bounds first, then Bitmap.Config.RGB_565 sampled decode
 * with ParcelFileDescriptor and ImageDecoder fallbacks) so Camera FileProvider URIs,
 * gallery content:// URIs, HEIC/WEBP/PNG, and 50MP/108MP photos compress reliably < 220 KB.
 */
object ImageCompressor {

    const val DEFAULT_MAX_LONGEST_EDGE_PX = 1080
    const val DEFAULT_INITIAL_QUALITY = 50
    const val MAX_BASE64_OUTPUT_BYTES = 220 * 1024
    const val DEFAULT_MAX_RAW_BYTES = 120 * 1024
    const val MAX_FIRESTORE_BASE64_CHARS = MAX_BASE64_OUTPUT_BYTES
    const val JPEG_DATA_URI_PREFIX = "data:image/jpeg;base64,"

    fun stripDataUriPrefix(base64OrDataUri: String): String {
        val trimmed = base64OrDataUri.trim()
        if (trimmed.startsWith("data:", ignoreCase = true)) {
            val commaIdx = trimmed.indexOf(',')
            if (commaIdx >= 0 && commaIdx + 1 < trimmed.length) {
                return trimmed.substring(commaIdx + 1).trim()
            }
        }
        return trimmed
    }

    fun estimateDataUriKb(base64DataUri: String): Int =
        ((base64DataUri.length + 1023) / 1024).coerceAtLeast(1)

    fun createTempCameraPhotoUri(context: Context, slotTag: String = "photo"): Uri? {
        return try {
            val safeTag = slotTag.lowercase().replace(Regex("[^a-z0-9_]"), "_").ifBlank { "photo" }
            val dir = File(context.cacheDir, "camera_photos").apply { mkdirs() }
            val file = File(dir, "${safeTag}_${System.currentTimeMillis()}.jpg")
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (_: Exception) {
            null
        }
    }

    fun clearTempCameraPhotos(context: Context): Int {
        return try {
            val dir = File(context.cacheDir, "camera_photos")
            if (!dir.exists()) return 0
            val files = dir.listFiles() ?: return 0
            var deleted = 0
            for (file in files) {
                if (file.isFile && runCatching { file.delete() }.getOrDefault(false)) {
                    deleted++
                }
            }
            deleted
        } catch (_: Exception) {
            0
        }
    }

    suspend fun decodeSampledBitmapFromUri(
        context: Context,
        uri: Uri,
        maxLongestEdge: Int = DEFAULT_MAX_LONGEST_EDGE_PX
    ): Bitmap? = withContext(Dispatchers.IO) {
        decodeUriToBoundedBitmapInternal(context.contentResolver, uri, maxLongestEdge)?.bitmap
    }

    suspend fun compressUriToBase64(
        context: Context,
        uri: Uri,
        maxLongestEdge: Int = DEFAULT_MAX_LONGEST_EDGE_PX,
        initialQuality: Int = DEFAULT_INITIAL_QUALITY,
        maxRawBytes: Int = DEFAULT_MAX_RAW_BYTES
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val decoded = decodeUriToBoundedBitmapInternal(context.contentResolver, uri, maxLongestEdge)
                ?: throw IllegalStateException("Unable to read or decode selected image file.")

            val baseBitmap = decoded.bitmap
            try {
                val oriented = if (decoded.alreadyOriented) {
                    baseBitmap
                } else {
                    runCatching { applyExifOrientation(baseBitmap, decoded.orientation) }
                        .getOrDefault(baseBitmap)
                }
                try {
                    encodeBitmapToBoundedBase64(
                        bitmap = oriented,
                        maxLongestEdge = maxLongestEdge,
                        initialQuality = initialQuality,
                        maxRawBytes = maxRawBytes
                    )
                } finally {
                    if (oriented !== baseBitmap && !oriented.isRecycled) {
                        oriented.recycle()
                    }
                }
            } finally {
                if (!baseBitmap.isRecycled) {
                    baseBitmap.recycle()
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

    fun decodeBase64ToBitmap(base64Data: String, maxEdge: Int = 1080): Bitmap? {
        val cleanPayload = stripDataUriPrefix(base64Data)
        if (cleanPayload.isBlank()) return null
        return try {
            val raw = Base64.decode(cleanPayload, Base64.DEFAULT)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val opts = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxEdge)
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeByteArray(raw, 0, raw.size, opts)
        } catch (_: Exception) {
            null
        }
    }

    private data class DecodedBitmapResult(
        val bitmap: Bitmap,
        val orientation: Int,
        val alreadyOriented: Boolean
    )

    private fun decodeUriToBoundedBitmapInternal(
        resolver: ContentResolver,
        uri: Uri,
        maxLongestEdge: Int
    ): DecodedBitmapResult? {
        val safeEdge = maxLongestEdge.coerceIn(240, 2048)
        val orientation = readExifOrientationSafe(resolver, uri)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsReadFromStream = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
                true
            } ?: false
        }.getOrDefault(false)

        if ((!boundsReadFromStream || bounds.outWidth <= 0 || bounds.outHeight <= 0)) {
            runCatching {
                resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor, null, bounds)
                }
            }
        }

        val initialSample = if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            calculateInSampleSize(bounds.outWidth, bounds.outHeight, safeEdge)
        } else {
            1
        }

        // Second fresh stream decode with RGB_565 + OOM step-up retries
        var currentSample = initialSample
        for (retry in 0..2) {
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = currentSample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bitmapAttempt = try {
                val streamBmp = runCatching {
                    resolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, decodeOpts)
                    }
                }.getOrNull()
                streamBmp ?: runCatching {
                    resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                        BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor, null, decodeOpts)
                    }
                }.getOrNull()
            } catch (_: OutOfMemoryError) {
                null
            }

            if (bitmapAttempt != null) {
                return DecodedBitmapResult(
                    bitmap = bitmapAttempt,
                    orientation = orientation,
                    alreadyOriented = false
                )
            }
            currentSample *= 2
        }

        // API 28+ ImageDecoder fallback for vendor URIs / HEIC / AVIF
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val imageDecoderBmp = runCatching {
                val source = ImageDecoder.createSource(resolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    val longest = max(w, h)
                    if (longest > safeEdge && longest > 0) {
                        val scale = safeEdge.toFloat() / longest.toFloat()
                        decoder.setTargetSize(
                            (w * scale).roundToInt().coerceAtLeast(1),
                            (h * scale).roundToInt().coerceAtLeast(1)
                        )
                    }
                }
            }.getOrNull()
            if (imageDecoderBmp != null) {
                return DecodedBitmapResult(
                    bitmap = imageDecoderBmp,
                    orientation = ExifInterface.ORIENTATION_NORMAL,
                    alreadyOriented = true
                )
            }
        }

        return null
    }

    private fun readExifOrientationSafe(resolver: ContentResolver, uri: Uri): Int {
        val fromStream = runCatching {
            resolver.openInputStream(uri)?.use { exifStream ->
                ExifInterface(exifStream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }
        }.getOrNull()
        if (fromStream != null && fromStream != ExifInterface.ORIENTATION_UNDEFINED) {
            return fromStream
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val fromFd = runCatching {
                resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    ExifInterface(pfd.fileDescriptor).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                }
            }.getOrNull()
            if (fromFd != null && fromFd != ExifInterface.ORIENTATION_UNDEFINED) {
                return fromFd
            }
        }
        return ExifInterface.ORIENTATION_NORMAL
    }

    private fun encodeBitmapToBoundedBase64(
        bitmap: Bitmap,
        maxLongestEdge: Int,
        initialQuality: Int,
        maxRawBytes: Int
    ): String {
        val targetMaxRawBytes = minOf(
            maxRawBytes.coerceAtLeast(32 * 1024),
            ((MAX_BASE64_OUTPUT_BYTES - JPEG_DATA_URI_PREFIX.length - 64) * 3) / 4
        )
        val startBitmap = flattenAlphaOntoWhiteIfNeeded(bitmap)
        val scaledInitial = scaleDownIfExceeds(startBitmap, maxLongestEdge)

        var working = scaledInitial
        try {
            val primaryQualities = listOf(
                initialQuality.coerceIn(40, 95),
                50,
                45,
                40
            ).distinct().sortedDescending()

            val baos = ByteArrayOutputStream()
            var bestDataUri: String? = null

            // Pass 1: scale <= maxLongestEdge (1080px), loop quality 50 -> 40 (~60-120 KB target)
            for (q in primaryQualities) {
                baos.reset()
                working.compress(Bitmap.CompressFormat.JPEG, q, baos)
                val bytes = baos.toByteArray()
                val candidate = JPEG_DATA_URI_PREFIX + Base64.encodeToString(bytes, Base64.NO_WRAP)
                if (bestDataUri == null || candidate.length < bestDataUri.length) {
                    bestDataUri = candidate
                }
                if (candidate.length < MAX_BASE64_OUTPUT_BYTES && bytes.size <= targetMaxRawBytes) {
                    return candidate
                }
            }

            // Pass 2+: progressive dimension step-downs if image was still > target size
            val fallbackEdges = listOf(960, 800, 640, 480)
            val fallbackQualities = listOf(50, 44, 38)
            for (edge in fallbackEdges) {
                if (max(working.width, working.height) > edge) {
                    val resized = scaleDownIfExceeds(working, edge)
                    if (working !== bitmap && working !== startBitmap && working !== scaledInitial && !working.isRecycled) {
                        working.recycle()
                    }
                    working = resized
                }
                for (q in fallbackQualities) {
                    baos.reset()
                    working.compress(Bitmap.CompressFormat.JPEG, q, baos)
                    val bytes = baos.toByteArray()
                    val candidate = JPEG_DATA_URI_PREFIX + Base64.encodeToString(bytes, Base64.NO_WRAP)
                    if (bestDataUri == null || candidate.length < bestDataUri.length) {
                        bestDataUri = candidate
                    }
                    if (candidate.length < MAX_BASE64_OUTPUT_BYTES && bytes.size <= targetMaxRawBytes) {
                        return candidate
                    }
                }
            }

            return bestDataUri ?: throw IllegalStateException("Compressed output was empty.")
        } finally {
            if (working !== bitmap && working !== startBitmap && working !== scaledInitial && !working.isRecycled) {
                working.recycle()
            }
            if (scaledInitial !== startBitmap && scaledInitial !== bitmap && !scaledInitial.isRecycled) {
                scaledInitial.recycle()
            }
            if (startBitmap !== bitmap && !startBitmap.isRecycled) {
                startBitmap.recycle()
            }
        }
    }

    private fun flattenAlphaOntoWhiteIfNeeded(bitmap: Bitmap): Bitmap {
        if (!bitmap.hasAlpha() && bitmap.config != Bitmap.Config.HARDWARE) {
            return bitmap
        }
        return runCatching {
            val out = Bitmap.createBitmap(
                bitmap.width.coerceAtLeast(1),
                bitmap.height.coerceAtLeast(1),
                Bitmap.Config.RGB_565
            )
            val canvas = Canvas(out)
            canvas.drawColor(Color.WHITE)
            canvas.drawBitmap(bitmap, 0f, 0f, null)
            out
        }.getOrDefault(bitmap)
    }

    private fun scaleDownIfExceeds(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val currentLongest = max(bitmap.width, bitmap.height)
        if (currentLongest <= maxEdge || currentLongest <= 0) return bitmap
        val scale = maxEdge.toFloat() / currentLongest.toFloat()
        val targetW = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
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
